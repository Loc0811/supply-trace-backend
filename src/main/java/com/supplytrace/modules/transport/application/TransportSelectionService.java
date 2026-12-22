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
import com.supplytrace.shared.web.PageResponse;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.*;

@Service
@RequiredArgsConstructor
public class TransportSelectionService {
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
      BigDecimal offeredPrice,
      String status,
      Instant expiresAt,
      Instant respondedAt) {}

  public record RevisionView(
      UUID id, int revisionNumber, BigDecimal tripPrice, boolean current, Instant submittedAt) {}

  public record BidView(
      UUID id, UUID transporterCompanyId, String status, List<RevisionView> revisions) {}

  public record AwardView(
      UUID id,
      UUID tripId,
      UUID transporterCompanyId,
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
      Instant bidDeadline) {}

  @Transactional
  public void internal(UUID trip) {
    var t = locks.lockReferences(trip);
    manage(t);
    state(t, "MANIFEST_LOCKED");
    if (!t.getSelectionMethod().equals("INTERNAL"))
      throw new BusinessRuleException("Internal dispatch requires INTERNAL selection.");
    operations.bundle(t.getOrganizerCompanyId(), "TRANSPORT");
    t.carrier(t.getOrganizerCompanyId());
    record(t, "TRANSPORT_ASSIGNED_INTERNAL", null);
  }

  @Transactional
  public InvitationView invite(UUID trip, Invitation in) {
    var t = locks.lockReferences(trip, null, in.transporterCompanyId(), null);
    manage(t);
    boolean directState =
        Set.of("MANIFEST_LOCKED", "OPEN_DIRECT").contains(t.getStatus())
            && t.getSelectionMethod().equals("DIRECT");
    if (!directState && !t.getStatus().equals("BIDDING_CLOSED"))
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

  @Transactional(readOnly = true)
  public List<InvitationView> invitations(UUID trip) {
    boolean org = organizer(trip);
    market.requireVisible(trip, authz.company().companyId());
    return invitations.visible(trip, authz.company().companyId(), org).stream()
        .map(this::view)
        .toList();
  }

  @Transactional(readOnly = true)
  public List<BidView> bids(UUID trip) {
    boolean org = organizer(trip);
    UUID company = authz.company().companyId();
    market.requireVisible(trip, company);
    var bb =
        bids.findByTripId(trip).stream()
            .filter(b -> org || b.getTransporterCompanyId().equals(company))
            .toList();
    var rr =
        bb.isEmpty()
            ? Map.<UUID, List<TransportBidRevision>>of()
            : revisions
                .findByBidIdInOrderByRevisionNumberAsc(
                    bb.stream().map(TransportBid::getId).toList())
                .stream()
                .collect(Collectors.groupingBy(TransportBidRevision::getBidId));
    return bb.stream().map(b -> bidView(b, rr.getOrDefault(b.getId(), List.of()))).toList();
  }

  @Transactional(readOnly = true)
  public List<AwardView> awards(UUID trip) {
    boolean org = organizer(trip);
    UUID company = authz.company().companyId();
    market.requireVisible(trip, company);
    return awards.findByTripId(trip).stream()
        .filter(a -> org || a.getTransporterCompanyId().equals(company))
        .map(this::view)
        .toList();
  }

  @Transactional(readOnly = true)
  public PageResponse<InvitationView> mine(Pageable page) {
    return PageResponse.from(
        invitations.findByTransporterCompanyId(authz.company().companyId(), page).map(this::view));
  }

  @Transactional(readOnly = true)
  public PageResponse<MarketView> market(Pageable p) {
    UUID company = authz.company().companyId();
    var trips = market.market(company, p);
    var ids = trips.stream().map(TransportMarketRepository.MarketTrip::id).toList();
    Map<UUID, List<String>> destinations = new HashMap<>();
    for (var stop : market.stops(ids))
      destinations
          .computeIfAbsent(stop.tripId(), k -> new ArrayList<>())
          .add(province(stop.destinationSnapshot()));
    Map<UUID, java.math.BigDecimal> weights = new HashMap<>();
    for (var weight : market.weights(ids)) weights.put(weight.tripId(), weight.weightKg());
    var rows =
        trips.stream()
            .map(
                t -> {
                  var places = destinations.getOrDefault(t.id(), List.of());
                  return new MarketView(
                      t.id(),
                      province(t.pickupSnapshot()),
                      places.stream().distinct().toList(),
                      places.size(),
                      weights.get(t.id()),
                      t.bidDeadline());
                })
            .toList();
    long total = market.count(company);
    return new PageResponse<>(
        rows,
        p.getPageNumber(),
        p.getPageSize(),
        total,
        (int) ((total + p.getPageSize() - 1) / p.getPageSize()));
  }

  private String province(String snapshot) {
    var n = json.readTree(snapshot);
    if (!n.hasNonNull("latitude") || !n.hasNonNull("longitude")) return "Chưa xác định";
    return provinces
        .lookup(n.get("latitude").asDouble(), n.get("longitude").asDouble())
        .map(ProvinceIndex.Province::name)
        .orElse("Ngoài dữ liệu tỉnh VN");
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
    return new InvitationView(
        i.getId(),
        i.getTripId(),
        i.getTransporterCompanyId(),
        i.getOfferedPrice(),
        i.getStatus(),
        i.getExpiresAt(),
        i.getRespondedAt());
  }

  private BidView bidView(TransportBid b, List<TransportBidRevision> r) {
    return new BidView(
        b.getId(),
        b.getTransporterCompanyId(),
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
    return new AwardView(
        a.getId(),
        a.getTripId(),
        a.getTransporterCompanyId(),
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
