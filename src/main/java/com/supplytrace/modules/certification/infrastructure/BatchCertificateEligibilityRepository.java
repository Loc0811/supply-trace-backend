package com.supplytrace.modules.certification.infrastructure;

import com.supplytrace.shared.exception.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class BatchCertificateEligibilityRepository {
  private final JdbcTemplate jdbc;

  public void requireEligible(UUID revision, UUID company) {
    // Lock parent first, matching CertificateService.review/revoke; then protect revision
    // publication.
    var parent =
        jdbc.queryForList(
            "select c.id from certificates c where c.id=(select certificate_id from"
                + " certificate_revisions where id=?) and c.company_id=? and c.scope='SUPPLY' and"
                + " c.status='ACTIVE' for share",
            revision,
            company);
    if (parent.isEmpty())
      throw new ResourceNotFoundException(
          "Active certificate was not found in this supplier company.");
    var rows =
        jdbc.queryForList(
"""
select r.id from certificate_revisions r where r.id=? and r.certificate_id=? and r.is_published and r.review_status='APPROVED'
and r.valid_from <= (clock_timestamp() at time zone 'Asia/Ho_Chi_Minh')::date
and (r.valid_until is null or r.valid_until >= (clock_timestamp() at time zone 'Asia/Ho_Chi_Minh')::date) for share
""",
            revision,
            parent.getFirst().get("id"));
    if (rows.isEmpty())
      throw new BusinessRuleException(
          "Certificate revision must be published, approved and currently valid.");
  }
}
