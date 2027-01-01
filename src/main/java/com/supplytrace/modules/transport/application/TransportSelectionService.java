package com.supplytrace.modules.transport.application;

import com.supplytrace.geo.ProvinceIndex;
import com.supplytrace.modules.access.application.*;
import com.supplytrace.modules.identity.application.CurrentActorProvider;
import com.supplytrace.modules.transport.api.TripDtos.*;
import com.supplytrace.modules.transport.domain.*;
import com.supplytrace.modules.transport.infrastructure.*;
import com.supplytrace.shared.audit.AuditLogService;
import com.supplytrace.shared.exception.*;
import com.supplytrace.shared.outbox.OutboxService;
import com.supplytrace.shared.persistence.SearchQuery;
import com.supplytrace.shared.persistence.SearchQueryRepository;
import com.supplytrace.shared.web.PageResponse;
import com.supplytrace.shared.web.Pageables;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.*;

@Service
@RequiredArgsConstructor
public class TransportSelectionService {
  private final SearchQueryRepository searches;
  private final TripRepository trips;
  private final TripStopRepository stops;
  private final TripLockService locks;
  private final com.supplytrace.modules.realtime.application.ConnectionRevocations revocations;
  private final TransportOperations operations;
  private final TransportMarketRepository market;
  private final TransportInvitationRepository invitations;
  private final TransportBidRepository bids;
  private final TransportBidRevisionRepository revisions;
  private final TransportAwardRepository awards;
  private final AuthorizationService authz;
  private final TripAccessEvaluator access;
  private final CurrentActorProvider actors;
  private final AuditLogService audit;
  private final OutboxService outbox;
  private final ObjectMapper json;
  private final ProvinceIndex provinces;

  public record InvitationView(
      UUID id,
      UUID tripId,
      UUID transporterCompanyId,
      String transporterCompanyName,
      BigDecimal offeredPrice,
      String status,
      Instant expiresAt,
      Instant respondedAt,
      String tripCode,
      BigDecimal transportWeightKg,
      BigDecimal estimatedDistanceKm,
      MarketLocation pickup,
      List<MarketStopView> stops) {}

  public record RevisionView(
      UUID id, int revisionNumber, BigDecimal tripPrice, boolean current, Instant submittedAt) {}

  public record BidView(
      UUID id,
      UUID transporterCompanyId,
      String transporterCompanyName,
      String status,
      List<RevisionView> revisions) {}

  public record AwardView(
      UUID id,
      UUID tripId,
      UUID transporterCompanyId,
      String transporterCompanyName,
      BigDecimal tripPrice,
      String status,
      Instant selectedAt,
      Instant revokedAt,
      String revocationReason) {}

  public record MarketView(
      UUID tripId,
      String pickupProvince,
      List<String> destinationProvinces,
      int stopCount,
      BigDecimal transportWeightKg,
      Instant bidDeadline,
      String tripCode,
      BigDecimal estimatedDistanceKm,
      MarketLocation pickup,
      List<MarketStopView> stops) {}

  public record MarketLocation(
      String province, String address, Double latitude, Double longitude) {}

  public record MarketStopView(
      int sequenceNumber,
      String province,
      String address,
      Double latitude,
      Double longitude,
      BigDecimal transportWeightKg) {}

  private record Route(
      MarketLocation pickup,
      List<MarketStopView> stops,
      BigDecimal transportWeightKg,
      BigDecimal estimatedDistanceKm) {}

  @Transactional
  public void internal(UUID trip) {
    var t = locks.lockReferences(trip);
    manage(t);
    state(t, "MANIFEST_LOCKED");
    operations.bundle(t.getOrganizerCompanyId(), "TRANSPORT");
    t.internal(t.getOrganizerCompanyId());
    record(t, "TRANSPORT_ASSIGNED_INTERNAL", null);
  }

  @Transactional
  public InvitationView invite(UUID trip, Invitation in) {
    var t = locks.lockReferences(trip, null, in.transporterCompanyId(), null);
    manage(t);
    if (!Set.of("MANIFEST_LOCKED", "OPEN_DIRECT", "BIDDING_CLOSED").contains(t.getStatus()))
      throw new ConflictException("Trip is not open for direct transport.");
    if (in.transporterCompanyId().equals(t.getOrganizerCompanyId()))
      throw new BusinessRuleException("Use INTERNAL dispatch for organizer's own fleet.");
    operations.requireActiveCompany(in.transporterCompanyId());
    operations.bundle(in.transporterCompanyId(), "TRANSPORT");
    if (awards.findByTripId(trip).stream().anyMatch(a -> a.getStatus().equals("ACTIVE")))
      throw new ConflictException("Trip already has an active carrier award.");
    Instant now = operations.now();
    if (!in.expiresAt().isAfter(now))
      throw new BusinessRuleException("Invitation expiry must be in the future.");
    market.expire(trip, now);
    if (market.pending(trip)) throw new ConflictException("Trip already has a pending invitation.");
    var i =
        invitations.saveAndFlush(
            new TransportInvitation(
                trip,
                in.transporterCompanyId(),
                in.offeredPrice(),
                in.expiresAt(),
                actors.current().userId(),
                now));
    t.direct();
    record(t, "TRANSPORT_INVITED", i.getId());
    return view(i);
  }

  @Transactional
  public InvitationView cancelInvite(UUID trip, UUID invitation) {
    var t = locks.lock(trip);
    manage(t);
    var i = invitations.findByIdAndTripId(invitation, trip).orElseThrow(this::missing);
    if (!i.getStatus().equals("PENDING")) throw new ConflictException("Invitation is not pending.");
    i.respond("CANCELLED", operations.now());
    record(t, "TRANSPORT_INVITATION_CANCELLED", i.getId());
    return view(i);
  }

  @Transactional
  public Object respond(UUID trip, UUID invitation, boolean accept) {
    UUID company = authz.company().companyId();
    UUID target = invitations.company(invitation, trip).orElseThrow(this::missing);
    if (!company.equals(target)) throw missing();
    var t =
        accept
            ? locks.lockReferences(trip, null, company, null)
            : locks.lock(trip, null, company, null);
    authz.require(access.canBidTransport());
    state(t, "OPEN_DIRECT");
    var i = invitations.findByIdAndTripId(invitation, trip).orElseThrow(this::missing);
    Instant now = operations.now();
    if (!i.getStatus().equals("PENDING"))
      throw new ConflictException("Invitation is no longer pending.");
    if (!now.isBefore(i.getExpiresAt())) throw new BusinessRuleException("Invitation expired.");
    operations.bundle(company, "TRANSPORT");
    i.respond(accept ? "ACCEPTED" : "REJECTED", now);
    if (!accept) {
      record(t, "TRANSPORT_INVITATION_REJECTED", i.getId());
      return view(i);
    }
    return select(t, company, null, null, i.getId(), i.getOfferedPrice(), now);
  }

  @Transactional
  public void open(UUID trip, Deadline in) {
    var t = locks.lock(trip);
    manage(t);
    boolean elapsed =
        t.getStatus().equals("OPEN_FOR_BIDDING")
            && t.getBidDeadline() != null
            && !operations.now().isBefore(t.getBidDeadline());
    if (!Set.of("MANIFEST_LOCKED", "OPEN_DIRECT", "BIDDING_CLOSED").contains(t.getStatus())
        && !elapsed)
      throw new ConflictException("Trip cannot open or extend bidding in this state.");
    Instant now = operations.now();
    market.expire(trip, now);
    if (market.pending(trip)) throw new ConflictException("Cancel the pending invitation first.");
    if (!in.bidDeadline().isAfter(now))
      throw new BusinessRuleException("Bid deadline must be in the future.");
    t.bidding(in.bidDeadline());
    record(t, "TRANSPORT_BIDDING_OPENED", null);
  }

  @Transactional
  public BidView bid(UUID trip, Bid in) {
    UUID company = authz.company().companyId();
    market.requireVisible(trip, company);
    var t = locks.lock(trip, null, company, null);
    authz.require(access.canBidTransport());
    if (company.equals(t.getOrganizerCompanyId()))
      throw new BusinessRuleException("Organizer cannot bid on its own transport.");
    Instant now = openNow(t);
    operations.bundle(company, "TRANSPORT");
    var b =
        bids.findByTripIdAndTransporterCompanyId(trip, company)
            .orElseGet(() -> new TransportBid(trip, company, now));
    var old = revisions.findByBidIdAndCurrentTrue(b.getId());
    int version = old.map(r -> r.getRevisionNumber() + 1).orElse(1);
    old.ifPresent(TransportBidRevision::supersede);
    revisions.flush();
    b.submit();
    bids.saveAndFlush(b);
    revisions.saveAndFlush(
        new TransportBidRevision(
            b.getId(), version, in.tripPrice(), actors.current().userId(), operations.now()));
    record(t, "TRANSPORT_BID_SUBMITTED", b.getId());
    return bidView(b, revisions.findByBidIdInOrderByRevisionNumberAsc(List.of(b.getId())));
  }

  @Transactional
  public void withdraw(UUID trip) {
    UUID company = authz.company().companyId();
    market.requireVisible(trip, company);
    var t = locks.lock(trip);
    openNow(t);
    var b = bids.findByTripIdAndTransporterCompanyId(trip, company).orElseThrow(this::missing);
    if (!b.getStatus().equals("SUBMITTED"))
      throw new ConflictException("Only submitted bids can be withdrawn.");
    b.withdraw(operations.now());
    record(t, "TRANSPORT_BID_WITHDRAWN", b.getId());
  }

  @Transactional
  public void close(UUID trip) {
    var t = locks.lock(trip);
    manage(t);
    state(t, "OPEN_FOR_BIDDING");
    Instant now = operations.now();
    t.close(now.isBefore(t.getBidDeadline()) ? now : t.getBidDeadline());
    record(t, "TRANSPORT_BIDDING_CLOSED", null);
  }

  @Transactional
  public AwardView award(UUID trip, Award in) {
    UUID carrier = bids.company(in.bidId(), trip).orElseThrow(this::missing);
    var t = locks.lockReferences(trip, null, carrier, null);
    manage(t);
    Instant now = operations.now();
    if (t.getStatus().equals("OPEN_FOR_BIDDING") && !now.isBefore(t.getBidDeadline()))
      t.close(t.getBidDeadline());
    state(t, "BIDDING_CLOSED");
    var b = bids.findByIdAndTripId(in.bidId(), trip).orElseThrow(this::missing);
    if (!b.getStatus().equals("SUBMITTED")) throw new ConflictException("Bid is not submitted.");
    operations.requireActiveCompany(carrier);
    operations.bundle(carrier, "TRANSPORT");
    var r = revisions.findByBidIdAndCurrentTrue(b.getId()).orElseThrow(this::missing);
    return select(t, carrier, b.getId(), r.getId(), null, r.getTripPrice(), operations.now());
  }

  private AwardView select(
      Trip t,
      UUID company,
      UUID bid,
      UUID revision,
      UUID invitation,
      BigDecimal price,
      Instant now) {
    if (awards.findByTripId(t.getId()).stream().anyMatch(a -> a.getStatus().equals("ACTIVE")))
      throw new ConflictException("Trip already has an active carrier award.");
    var a =
        awards.saveAndFlush(
            new TransportAward(
                t.getId(),
                company,
                bid,
                revision,
                invitation,
                price,
                actors.current().userId(),
                now));
    for (var b : bids.findByTripId(t.getId())) {
      if (b.getId().equals(bid)) b.select();
      else if (b.getStatus().equals("SUBMITTED")) b.notSelected();
    }
    t.carrier(company);
    record(t, "TRANSPORT_AWARDED", a.getId());
    return view(a);
  }

  @Transactional
  public AwardView revoke(UUID trip, UUID award, Revoke in) {
    var t = locks.lockReferences(trip);
    manage(t);
    state(t, "CARRIER_ASSIGNED");
    var a = awards.findByIdAndTripId(award, trip).orElseThrow(this::missing);
    if (!a.getStatus().equals("ACTIVE")) throw new ConflictException("Award is no longer active.");
    Instant now = operations.now();
    if (in.reopenMode().equals("OPEN_FOR_BIDDING")
        && (in.newBidDeadline() == null || !in.newBidDeadline().isAfter(now)))
      throw new BusinessRuleException("A future deadline is required.");
    var bb = bids.findByTripId(trip);
    if (in.reopenMode().equals("BIDDING_CLOSED")
        && bb.stream()
            .noneMatch(
                b ->
                    b.getStatus().equals("NOT_SELECTED")
                        && !b.getTransporterCompanyId().equals(a.getTransporterCompanyId())))
      throw new BusinessRuleException("Closed bidding needs another non-selected carrier.");
    operations.closeAssignments(trip, now);
    a.revoke(actors.current().userId(), now, in.reason().trim());
    awards.flush();
    for (var b : bb) {
      if (b.getTransporterCompanyId().equals(a.getTransporterCompanyId())) b.withdraw(now);
      else if (b.getStatus().equals("NOT_SELECTED")) b.submit();
    }
    t.reopen(in.reopenMode(), in.newBidDeadline(), now);
    record(t, "TRANSPORT_AWARD_REVOKED", a.getId());
    revocations.changed();
    return view(a);
  }

  @Transactional(readOnly = true, timeout = 5)
  public List<InvitationView> invitations(UUID trip) {
    boolean org = organizer(trip);
    market.requireVisible(trip, authz.company().companyId());
    var rows =
        searches.window(
            TransportInvitation.class,
            new SearchQuery(" from transport_invitations i", "i", "i.created_at desc,i.id desc")
                .and("i.trip_id=:trip", "trip", trip)
                .and(":host or i.transporter_company_id=:company", "host", org)
                .param("company", authz.company().companyId()),
            200);
    var names =
        operations.companyNames(
            rows.stream().map(TransportInvitation::getTransporterCompanyId).toList());
    return rows.stream().map(i -> view(i, names)).toList();
  }

  @Transactional(readOnly = true, timeout = 5)
  public List<BidView> bids(UUID trip) {
    boolean org = organizer(trip);
    UUID company = authz.company().companyId();
    market.requireVisible(trip, company);
    var bb =
        searches.window(
            TransportBid.class,
            new SearchQuery(" from transport_bids b", "b", "b.created_at desc,b.id desc")
                .and("b.trip_id=:trip", "trip", trip)
                .and(":host or b.transporter_company_id=:company", "host", org)
                .param("company", company),
            200);
    var rr =
        bb.isEmpty()
            ? Map.<UUID, List<TransportBidRevision>>of()
            : revisions
                .findByBidIdInOrderByRevisionNumberAsc(
                    bb.stream().map(TransportBid::getId).toList())
                .stream()
                .collect(Collectors.groupingBy(TransportBidRevision::getBidId));
    var names =
        operations.companyNames(bb.stream().map(TransportBid::getTransporterCompanyId).toList());
    return bb.stream().map(b -> bidView(b, rr.getOrDefault(b.getId(), List.of()), names)).toList();
  }

  @Transactional(readOnly = true, timeout = 5)
  public List<AwardView> awards(UUID trip) {
    boolean org = organizer(trip);
    UUID company = authz.company().companyId();
    market.requireVisible(trip, company);
    var rows =
        searches.window(
            TransportAward.class,
            new SearchQuery(" from transport_awards a", "a", "a.selected_at desc,a.id desc")
                .and("a.trip_id=:trip", "trip", trip)
                .and(":host or a.transporter_company_id=:company", "host", org)
                .param("company", company),
            200);
    var names =
        operations.companyNames(
            rows.stream().map(TransportAward::getTransporterCompanyId).toList());
    return rows.stream().map(a -> view(a, names)).toList();
  }

  @Transactional(readOnly = true, timeout = 5)
  public PageResponse<InvitationView> mine(Pageable page) {
    page = Pageables.sanitize(page, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
    var rows = invitations.findByTransporterCompanyId(authz.company().companyId(), page);
    var names =
        operations.companyNames(
            rows.getContent().stream().map(TransportInvitation::getTransporterCompanyId).toList());
    var tripRows =
        market.tripsByIds(
            rows.getContent().stream().map(TransportInvitation::getTripId).distinct().toList());
    var routes = routes(tripRows.values());
    return PageResponse.from(
        rows.map(i -> view(i, names, tripRows.get(i.getTripId()), routes.get(i.getTripId()))));
  }

  @Transactional(readOnly = true, timeout = 5)
  public PageResponse<MarketView> market(String q, Pageable p) {
    p = Pageables.sanitize(p, Sort.unsorted());
    UUID company = authz.company().companyId();
    var trips = market.market(company, q, p);
    var routes = routes(trips);
    var rows =
        trips.stream()
            .map(
                t -> {
                  var route = routes.get(t.id());
                  return new MarketView(
                      t.id(),
                      route.pickup().province(),
                      route.stops().stream().map(MarketStopView::province).distinct().toList(),
                      route.stops().size(),
                      route.transportWeightKg(),
                      t.bidDeadline(),
                      t.code(),
                      route.estimatedDistanceKm(),
                      route.pickup(),
                      route.stops());
                })
            .toList();
    return Pageables.response(rows, p, () -> market.count(company, q));
  }

  private Map<UUID, Route> routes(Collection<TransportMarketRepository.MarketTrip> trips) {
    if (trips.isEmpty()) return Map.of();
    var ids = trips.stream().map(TransportMarketRepository.MarketTrip::id).toList();
    var weights = market.stopWeights(ids);
    Map<UUID, List<MarketStopView>> stopsByTrip = new HashMap<>();
    for (var stop : market.stops(ids)) {
      var location = location(stop.destinationSnapshot());
      stopsByTrip
          .computeIfAbsent(stop.tripId(), key -> new ArrayList<>())
          .add(
              new MarketStopView(
                  stop.sequenceNumber(),
                  location.province(),
                  location.address(),
                  location.latitude(),
                  location.longitude(),
                  weights.get(stop.stopId())));
    }
    Map<UUID, BigDecimal> totalWeights = new HashMap<>();
    for (var weight : market.weights(ids)) totalWeights.put(weight.tripId(), weight.weightKg());
    Map<UUID, Route> result = new HashMap<>();
    for (var trip : trips) {
      var pickup = location(trip.pickupSnapshot());
      var stops = List.copyOf(stopsByTrip.getOrDefault(trip.id(), List.of()));
      result.put(
          trip.id(),
          new Route(pickup, stops, totalWeights.get(trip.id()), distance(pickup, stops)));
    }
    return result;
  }

  private MarketLocation location(String snapshot) {
    var node = snapshot == null ? json.createObjectNode() : json.readTree(snapshot);
    Double latitude = coordinate(node, "latitude", 90);
    Double longitude = coordinate(node, "longitude", 180);
    String province =
        latitude == null || longitude == null
            ? "Chưa xác định"
            : provinces
                .lookup(latitude, longitude)
                .map(ProvinceIndex.Province::name)
                .orElse("Ngoài dữ liệu tỉnh VN");
    String address =
        node != null && node.hasNonNull("address") && node.get("address").isString()
            ? node.get("address").asString()
            : null;
    return new MarketLocation(province, address, latitude, longitude);
  }

  private Double coordinate(JsonNode node, String field, double limit) {
    if (node == null || !node.hasNonNull(field) || !node.get(field).isNumber()) return null;
    double value = node.get(field).asDouble();
    return Double.isFinite(value) && Math.abs(value) <= limit ? value : null;
  }

  private BigDecimal distance(MarketLocation pickup, List<MarketStopView> stops) {
    if (pickup.latitude() == null || pickup.longitude() == null) return null;
    double latitude = pickup.latitude(), longitude = pickup.longitude(), total = 0;
    for (var stop : stops) {
      if (stop.latitude() == null || stop.longitude() == null) return null;
      double start = Math.toRadians(latitude), end = Math.toRadians(stop.latitude());
      double sinLat = Math.sin((end - start) / 2);
      double sinLon = Math.sin(Math.toRadians(stop.longitude() - longitude) / 2);
      double a = sinLat * sinLat + Math.cos(start) * Math.cos(end) * sinLon * sinLon;
      total += 6371.0088 * 2 * Math.asin(Math.sqrt(Math.max(0, Math.min(1, a))));
      latitude = stop.latitude();
      longitude = stop.longitude();
    }
    return BigDecimal.valueOf(total).setScale(1, RoundingMode.HALF_UP);
  }

  private boolean organizer(UUID trip) {
    return access.canViewTripAsParticipant(trip)
        && trips
            .findById(trip)
            .map(t -> t.getOrganizerCompanyId().equals(authz.company().companyId()))
            .orElse(false);
  }

  private void manage(Trip t) {
    authz.require(access.canManageTrip(t.getId()));
  }

  private Instant openNow(Trip t) {
    Instant now = operations.now();
    if (!t.getStatus().equals("OPEN_FOR_BIDDING")
        || t.getBidDeadline() == null
        || !now.isBefore(t.getBidDeadline()))
      throw new BusinessRuleException("Transport bidding is closed or expired.");
    return now;
  }

  private void state(Trip t, String s) {
    if (!t.getStatus().equals(s)) throw new ConflictException("Trip must be " + s + ".");
  }

  private ResourceNotFoundException missing() {
    return new ResourceNotFoundException("Transport selection record was not found in this scope.");
  }

  private InvitationView view(TransportInvitation i) {
    return view(i, operations.companyNames(List.of(i.getTransporterCompanyId())));
  }

  private InvitationView view(TransportInvitation i, Map<UUID, String> names) {
    return view(i, names, null, null);
  }

  private InvitationView view(
      TransportInvitation i,
      Map<UUID, String> names,
      TransportMarketRepository.MarketTrip trip,
      Route route) {
    return new InvitationView(
        i.getId(),
        i.getTripId(),
        i.getTransporterCompanyId(),
        names.get(i.getTransporterCompanyId()),
        i.getOfferedPrice(),
        i.getStatus(),
        i.getExpiresAt(),
        i.getRespondedAt(),
        trip == null ? null : trip.code(),
        route == null ? null : route.transportWeightKg(),
        route == null ? null : route.estimatedDistanceKm(),
        route == null ? null : route.pickup(),
        route == null ? null : route.stops());
  }

  private BidView bidView(TransportBid b, List<TransportBidRevision> r) {
    return bidView(b, r, operations.companyNames(List.of(b.getTransporterCompanyId())));
  }

  private BidView bidView(TransportBid b, List<TransportBidRevision> r, Map<UUID, String> names) {
    return new BidView(
        b.getId(),
        b.getTransporterCompanyId(),
        names.get(b.getTransporterCompanyId()),
        b.getStatus(),
        r.stream()
            .map(
                x ->
                    new RevisionView(
                        x.getId(),
                        x.getRevisionNumber(),
                        x.getTripPrice(),
                        x.isCurrent(),
                        x.getSubmittedAt()))
            .toList());
  }

  private AwardView view(TransportAward a) {
    return view(a, operations.companyNames(List.of(a.getTransporterCompanyId())));
  }

  private AwardView view(TransportAward a, Map<UUID, String> names) {
    return new AwardView(
        a.getId(),
        a.getTripId(),
        a.getTransporterCompanyId(),
        names.get(a.getTransporterCompanyId()),
        a.getTripPrice(),
        a.getStatus(),
        a.getSelectedAt(),
        a.getRevokedAt(),
        a.getRevocationReason());
  }

  private void record(Trip t, String e, UUID entity) {
    audit.record(
        actors.current().userId(),
        authz.company().companyId(),
        null,
        e,
        "TRIP",
        t.getId(),
        entity == null ? Map.of() : Map.of("selectionId", entity));
    outbox.enqueue(
        "TRIP",
        t.getId(),
        "domain.events",
        e,
        entity == null
            ? Map.of("tripId", t.getId())
            : Map.of("tripId", t.getId(), "selectionId", entity));
  }
}
