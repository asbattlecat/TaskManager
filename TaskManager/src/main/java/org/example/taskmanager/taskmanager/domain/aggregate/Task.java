package org.example.taskmanager.taskmanager.domain.aggregate;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.taskmanager.taskmanager.domain.entity.Comment;
import org.example.taskmanager.taskmanager.domain.entity.Tag;
import org.example.taskmanager.taskmanager.domain.enums.*;
import org.example.taskmanager.taskmanager.infrastructure.exception.AlreadyExistsException;
import org.springframework.validation.annotation.Validated;

import java.time.Instant;
import java.util.*;

@Slf4j
@Getter
@Entity
@Validated
@NoArgsConstructor
@Table(name = "task")
public class Task extends AggregateRoot {
  @Id
  private UUID id;

  @Column(nullable = false)
  private ArchiveState archiveState;

  @Column(nullable = false)
  private UUID boardId;

  // ========== для kanban ==========
  @Column
  private UUID columnId;
  // ========== для kanban ==========

  @Column(nullable = false)
  private String name;

  @Column
  private String description;

  @Column(nullable = false)
  @Enumerated(EnumType.STRING)
  private TaskStatus status;

  @Column(nullable = false)
  @Enumerated(EnumType.STRING)
  private TaskPriority priority;

  @Column
  private UUID assigneeId;

  @Column(nullable = false, updatable = false)
  private UUID creatorId;

  @Column
  private Instant deadline;

  @Column(nullable = false, updatable = false)
  private Instant createdAt;

  @Column
  private Instant updatedAt = null;

  @Version
  private Long version;

  @ElementCollection(
          fetch = FetchType.LAZY
  )
  @CollectionTable(
          name = "task_tag",
          joinColumns = @JoinColumn(name = "task_id"),
          uniqueConstraints = @UniqueConstraint(columnNames = {"task_id", "tag_ids"})
  )
  @Column(nullable = false, name = "tag_ids")
  private Set<UUID> tagIds = new HashSet<>();

  public Task(
          @NotNull  UUID boardId,
                    UUID columnId,
          @NotBlank String name,
                    String description,
          @NotNull  TaskStatus status,
          @NotNull  TaskPriority priority,
                    UUID assigneeId,
          @NotNull  UUID creatorId,
                    Instant deadline
  ) {
    if (status != TaskStatus.TODO) {
      throw new IllegalArgumentException("Cannot create task with status " + status + ", must be TO_DO");
    }
    id = UUID.randomUUID();

    archiveState = ArchiveState.ACTIVE;

    this.boardId = boardId;
    this.columnId = columnId;
    this.name = name;
    this.description = description;
    this.status = status;
    this.priority = priority;
    this.assigneeId = assigneeId;
    this.creatorId = creatorId;
    this.deadline = deadline;

    createdAt = Instant.now();
  }

  @Override
  public boolean equals(Object object) {
    if (this == object) return true;
    if (!(object instanceof Task task)) return false;
    return id != null && id.equals(task.id);
  }

  @Override
  public int hashCode() {
    return Objects.hashCode(id);
  }

  // =========== архивация/разархивация =============

  public void archive(@NotNull ArchiveReason reason) {
    log.info("Task archive operation starts, id={}, reason={}", id, reason);
    if (archiveState != ArchiveState.ACTIVE) {
      throw new IllegalStateException("Task is already archived");
    }

    if (reason == ArchiveReason.USER_ACTION) {
      archiveState = ArchiveState.USER_ARCHIVED;
    } else {
      archiveState = ArchiveState.PARENT_ARCHIVED;
    }

    log.info("Task archived, id={}, reason={}", id, reason);
//    registerEvent(new TaskArchivedEvent(id));
    touch();
  }

  public void unarchive(@NotNull UnarchiveReason reason) {
    log.info("Task unarchive operation starts, id={}, reason={}", id, reason);
    if (archiveState == ArchiveState.ACTIVE) {
      throw new IllegalStateException("Task is already active, cannot unarchive");
    }

    if (!canBeUnarchived(reason)) throw new IllegalStateException("Task cannot be unarchived");

    archiveState = ArchiveState.ACTIVE;

    log.info("Task unarchived, id={}, reason={}", id, reason);
//    registerEvent(new TaskUnarchivedEvent(id));
    touch();
  }

  public boolean canBeUnarchived(UnarchiveReason reason) {
    return switch (archiveState) {
      case USER_ARCHIVED ->
              reason == UnarchiveReason.USER_ACTION;
      case PARENT_ARCHIVED ->
              true;
      case ACTIVE ->
              false;
    };
  }

  // ============= изменение полей =========================

  // перед вызовом этого метода нужно проверить, является ли task частью kanban доски
  public void changeColumnId(UUID newColumnId) {
    if (Objects.equals(columnId, newColumnId)) return;
    requireActive("changeColumnId");

    UUID old = columnId;
    this.columnId = newColumnId;
    touch();
    log.debug("Task changeColumnId completed, id={}, old={}, new={}", id, old, newColumnId);
  }

  public void changeName(@NotBlank String newName) {
    if (Objects.equals(name, newName)) return;
    requireActive("changeName");

    String old = name;
    this.name = newName;
    touch();
    log.debug("Task changeName completed, id={}, old={}, new={}", id, old, newName);
  }

  public void changeDescription(String newDescription) {
    if (Objects.equals(description, newDescription)) return;
    requireActive("changeDescription");

    String old = description;
    this.description = newDescription;
    touch();
    log.debug("Task changeDescription completed, id={}, old={}, new={}", id, old, newDescription);
  }

  public void changeStatus(@NotNull TaskStatus newStatus) {
    log.info("Task changeStatus operation starts, id={}, newStatus={}", id, newStatus);
    if (status == newStatus) return;
    requireActive("changeStatus");

    TaskStatus old = status;
    this.status = newStatus;
    touch();
    log.debug("Task changeStatus completed, id={}, old={}, new={}", id, old, newStatus);
  }

  public void changePriority(@NotNull TaskPriority newPriority) {
    if (priority == newPriority) return;
    requireActive("changePriority");

    TaskPriority old = priority;
    this.priority = newPriority;
    touch();
    log.debug("Task changePriority completed, id={}, old={}, new={}", id, old, newPriority);
  }

  public void changeAssigneeId(UUID newAssigneeId) {
    log.info("Task changeAssigneeId operation starts, id={}, newAssigneeId={}", id, newAssigneeId);
    if(Objects.equals(assigneeId, newAssigneeId)) return;
    requireActive("changeAssigneeId");

    UUID old = assigneeId;
    this.assigneeId = newAssigneeId;
    touch();
    log.debug("Task changeAssignee completed, id={}, old={}, new={}", id, old, newAssigneeId);
  }

  public void changeDeadline(Instant newDeadline) {
    if (Objects.equals(deadline, newDeadline)) return;
    requireActive("changeDeadline");

    Instant old = deadline;
    this.deadline = newDeadline;
    touch();
    log.debug("Task changeDeadline completed, id={}, old={}, new={}", id, old, newDeadline);
  }

  public UUID addTag(@NotNull UUID tagId) {
    requireActive("addTag");

    boolean exists = tagIds.contains(tagId);
    if (exists)
      throw new AlreadyExistsException("Tag already exists, tag name:" + name);

    tagIds.add(tagId);
    touch();

    log.debug("Task addTag completed, id={}, tagId={}", id, tagId);
    return tagId;
  }

  // ===================== вспомогательные методы =====================

  private void requireActive(String operationName) {
    if (archiveState != ArchiveState.ACTIVE)
      throw new IllegalStateException("Cannot do " + operationName + ", task is archived, id=" + id);
  }

  private void touch() {
    updatedAt = Instant.now();
  }
}
