package com.supplytrace.modules.company.api;

import com.supplytrace.modules.company.api.OwnershipTransferDtos.*;
import com.supplytrace.modules.company.application.OwnershipTransferService;
import jakarta.validation.Valid;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/companies/{companyId}/ownership-transfers")
@RequiredArgsConstructor
public class OwnershipTransferController {
  private final OwnershipTransferService transfers;

  @GetMapping
  @PreAuthorize("@authz.isCompanyMember(#companyId)")
  public List<View> list(@PathVariable UUID companyId) {
    return transfers.list(companyId);
  }

  @PostMapping
  @PreAuthorize("@authz.isCompanyMember(#companyId)")
  @ResponseStatus(HttpStatus.CREATED)
  public View create(@PathVariable UUID companyId, @Valid @RequestBody Create input) {
    return transfers.create(companyId, input);
  }

  @PostMapping("/{transferId}/accept")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void accept(@PathVariable UUID companyId, @PathVariable UUID transferId) {
    transfers.resolve(companyId, transferId, "ACCEPTED");
  }

  @PostMapping("/{transferId}/reject")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void reject(@PathVariable UUID companyId, @PathVariable UUID transferId) {
    transfers.resolve(companyId, transferId, "REJECTED");
  }

  @PostMapping("/{transferId}/cancel")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void cancel(@PathVariable UUID companyId, @PathVariable UUID transferId) {
    transfers.resolve(companyId, transferId, "CANCELLED");
  }
}
