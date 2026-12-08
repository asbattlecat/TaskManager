package org.example.taskmanager.taskmanager.domain.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.taskmanager.taskmanager.domain.aggregate.Task;
import org.example.taskmanager.taskmanager.domain.enums.TagColor;
import org.springframework.validation.annotation.Validated;

import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * Сущность для постановки "метки" на Task сущность.
 * Запоминается после создания в рамках Workspace (когда создали, он может быть добавлен
 * повторно к другому Task).
 *
 */
@Getter
@NoArgsConstructor
@Entity
@Validated
@Slf4j
public class Tag {
  @Id
  private UUID id;

  @Column(nullable = false)
  private UUID workspaceId;

  @Column(nullable = false)
  private String name;

  // для поиска и проверки уникальности
  @Column(nullable = false)
  private String normalizedName;

  @Column(nullable = false)
  @Enumerated(EnumType.STRING)
  private TagColor color;

  @Column(nullable = false, updatable = false)
  private Instant createdAt;

  @Column
  private Instant updatedAt = null;

  @Version
  private Long version;

  public Tag(
          @NotNull UUID workspaceId,
          @NotBlank String name,
          @NotNull TagColor color
  ) {
    id = UUID.randomUUID();

    this.workspaceId = workspaceId;
    this.name = name;
    this.color = color;

    this.normalizedName = name.toLowerCase();
    createdAt = Instant.now();
  }

  public void changeName(@NotBlank String newName) {
    if (Objects.equals(name, newName)) return;

    String old = name;
    this.name = newName;
    this.normalizedName = newName.toLowerCase();

    touch();
    log.debug("Tag changeName completed, id={}, old={}, new={}", id, old, newName);
  }

  public void changeColor(@NotNull TagColor newColor) {
    if (this.color.equals(newColor)) return;

    TagColor old = this.color;
    this.color = newColor;

    touch();
    log.debug("Tag changeColor completed, id={}, old={}, new={}", id, old, newColor);
  }

  @Override
  public boolean equals(Object object) {
    if (object == this) return true;
    if (!(object instanceof Tag tag)) return false;

    return id != null &&
            (id.equals(tag.id) ||
                    (normalizedName.equals(tag.normalizedName) && color.equals(tag.color)));
  }

  @Override
  public int hashCode() {
    return Objects.hashCode(id);
  }

  // =========== helpers =================

  private void touch() {
    updatedAt = Instant.now();
  }
}
