package com.teamflow.task;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LabelRepository extends JpaRepository<Label, UUID> {

    List<Label> findAllByWorkspaceIdOrderByNameAsc(UUID workspaceId);

    Optional<Label> findByIdAndWorkspaceId(UUID id, UUID workspaceId);

    List<Label> findAllByIdInAndWorkspaceId(Collection<UUID> ids, UUID workspaceId);

    boolean existsByWorkspaceIdAndNameIgnoreCase(UUID workspaceId, String name);

    boolean existsByWorkspaceIdAndNameIgnoreCaseAndIdNot(UUID workspaceId, String name, UUID id);
}
