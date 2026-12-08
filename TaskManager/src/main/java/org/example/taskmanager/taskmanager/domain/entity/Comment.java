package org.example.taskmanager.taskmanager.domain.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.taskmanager.taskmanager.domain.aggregate.Task;
import org.springframework.validation.annotation.Validated;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Slf4j
@Getter
@Entity
@Validated
@NoArgsConstructor
public class Comment {
  @Id
  private UUID id;

  @Column(nullable = false)
  private UUID taskId;

  // это WorkspaceMemberId по сути
  @Column(nullable = false, updatable = false)
  private UUID authorMemberId;

  @Column(nullable = false)
  private String content;

  @Column(nullable = false, updatable = false)
  private Instant createdAt;

  @Column
  private Instant updatedAt = null;

  @Version
  private Long version;

  public Comment(
          @NotNull UUID taskId,
          @NotNull UUID authorMemberId,
          @NotBlank String content
  ) {
    id = UUID.randomUUID();

    this.taskId = taskId;
    this.authorMemberId = authorMemberId;
    this.content = content;

    this.createdAt = Instant.now();
  }

  public void changeContent(@NotBlank String newContent) {
    if (Objects.equals(this.content, newContent)) return;

    String old = content;
    this.content = newContent;

    touch();
    log.debug("Comment changeContent completed, id={}, old={}, new={}", id, old, newContent);
  }

  @Override
  public boolean equals(Object object) {
    if (this == object) return true;
    if (!(object instanceof Comment comment)) return false;
    return id != null && Objects.equals(id, comment.id);
  }

  @Override
  public int hashCode() {
    return Objects.hashCode(id);
  }

  // =================== helpers ===============

  private void touch() {
    updatedAt = Instant.now();
  }
}
