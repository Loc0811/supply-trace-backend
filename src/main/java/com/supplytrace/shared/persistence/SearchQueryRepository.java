package com.supplytrace.shared.persistence;

import com.supplytrace.shared.web.Pageables;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class SearchQueryRepository {
  private final EntityManager em;

  @SuppressWarnings("unchecked")
  public <T> java.util.List<T> window(Class<T> type, SearchQuery spec, int limit) {
    if (limit < 1 || limit > 200)
      throw new com.supplytrace.shared.exception.BadRequestException("Invalid limit.");
    var query =
        em.createNativeQuery(
            "select " + spec.alias + ".*" + spec.from + spec.where + " order by " + spec.order,
            type);
    spec.args.forEach(query::setParameter);
    query.setHint("jakarta.persistence.query.timeout", 5000);
    query.setMaxResults(limit);
    return query.getResultList();
  }

  @SuppressWarnings("unchecked")
  public <T> Page<T> page(Class<T> type, SearchQuery spec, Pageable page) {
    if (page == null
        || page.isUnpaged()
        || page.getPageSize() > Pageables.MAX_PAGE_SIZE
        || page.getOffset() > Pageables.MAX_OFFSET)
      throw new com.supplytrace.shared.exception.BadRequestException("Invalid query page.");
    var query =
        em.createNativeQuery(
            "select " + spec.alias + ".*" + spec.from + spec.where + " order by " + spec.order,
            type);
    spec.args.forEach(query::setParameter);
    query.setHint("jakarta.persistence.query.timeout", 5000);
    query.setFirstResult(Math.toIntExact(page.getOffset()));
    query.setMaxResults(page.getPageSize());
    java.util.List<T> rows = query.getResultList();
    return Pageables.entityPage(
        rows,
        page,
        () -> {
          var count = em.createNativeQuery("select count(*)" + spec.from + spec.where, Long.class);
          spec.args.forEach(count::setParameter);
          count.setHint("jakarta.persistence.query.timeout", 5000);
          return ((Number) count.getSingleResult()).longValue();
        });
  }
}
