package com.supplytrace.modules.storage.infrastructure;

import com.supplytrace.modules.storage.domain.FileObject;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface FileObjectRepository extends JpaRepository<FileObject, UUID> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select e from FileObject e where e.id=:id")
  Optional<FileObject> lock(@Param("id") UUID id);

  Optional<FileObject> findByIdAndOwnerCompanyId(UUID id, UUID company);

  Optional<FileObject> findByIdAndOwnerCompanyIdIsNullAndUploadedBy(UUID id, UUID uploadedBy);
}
