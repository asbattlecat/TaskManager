package org.example.taskmanager.taskmanager.service;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.extern.slf4j.Slf4j;
import org.example.taskmanager.taskmanager.controller.dto.response.TagDto;
import org.example.taskmanager.taskmanager.domain.entity.Tag;
import org.example.taskmanager.taskmanager.domain.enums.RootEntityType;
import org.example.taskmanager.taskmanager.domain.enums.TagColor;
import org.example.taskmanager.taskmanager.domain.port.WorkspaceAccessPort;
import org.example.taskmanager.taskmanager.infrastructure.exception.AlreadyExistsException;
import org.example.taskmanager.taskmanager.infrastructure.exception.NotFoundException;
import org.example.taskmanager.taskmanager.mapper.TagMapper;
import org.example.taskmanager.taskmanager.repository.TagRepository;
import org.example.taskmanager.taskmanager.service.interfaces.TagService;
import org.example.taskmanager.taskmanager.service.interfaces.WorkspaceAccessChecker;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@Slf4j
public class TagServiceImpl implements TagService {
  private final WorkspaceAccessChecker workspaceAccessChecker;
  private final WorkspaceAccessPort workspaceAccessPort;
  private final TagRepository tagRepository;
  private final TagMapper tagMapper;

  public TagServiceImpl(
          WorkspaceAccessChecker workspaceAccessChecker,
          WorkspaceAccessPort workspaceAccessPort,
          TagRepository tagRepository,
          TagMapper tagMapper
  ) {
    this.workspaceAccessChecker = workspaceAccessChecker;
    this.workspaceAccessPort = workspaceAccessPort;
    this.tagRepository = tagRepository;
    this.tagMapper = tagMapper;
  }

  @Transactional
  @Override
  public TagDto create(
          @NotNull UUID workspaceId,
          @NotBlank String name,
          @NotNull TagColor color,
          @NotNull UUID creatorMemberId
  ) {
    log.info("Creating tag, workspaceId={}, name={}, color={}, creatorMemberId={}",
            workspaceId, name, color, creatorMemberId);
    /*
      Здесь плюсом проводится проверка:
         наличия в репозитории Workspace с таким ID
     */
    workspaceAccessChecker.checkMembersPartOfWorkspace(RootEntityType.WORKSPACE, workspaceId, creatorMemberId);

    String normalizedName = name.toLowerCase();
    if (tagRepository.existsByNormalizedNameAndColor(normalizedName, color)) {
      throw new AlreadyExistsException("Tag with normalizedName=" + normalizedName
              + " and color=" + color + " already exists");
    }

    Tag tag = new Tag(workspaceId, name, color);
    tagRepository.save(tag);

    log.debug("Tag created and saved in database, tagId={}", tag.getId());
    return tagMapper.toDto(tag);
  }

  @Transactional
  @Override
  public TagDto delete(UUID tagId, UUID workspaceMemberId) {
    workspaceAccessChecker.checkMembersPartOfWorkspace(RootEntityType.TAG, tagId, workspaceMemberId);

    Tag tag = getTag(tagId);
    tagRepository.delete(tag);

    log.debug("TagService delete completed, tagId={}", tagId);
    return tagMapper.toDto(tag);
  }

  @Transactional
  @Override
  public TagDto changeName(UUID tagId, String newName, UUID workspaceMemberId) {
    workspaceAccessChecker.checkMembersPartOfWorkspace(RootEntityType.TAG, tagId, workspaceMemberId);

    Tag tag = getTag(tagId);
    String old = tag.getName();

    tag.changeName(newName);
    tagRepository.save(tag);

    log.debug("TagService changeName completed, tadId={}, old={}, new={}", tagId, old, newName);
    return tagMapper.toDto(tag);
  }

  @Transactional
  @Override
  public TagDto changeColor(UUID tagId, TagColor newColor, UUID workspaceMemberId) {
    workspaceAccessChecker.checkMembersPartOfWorkspace(RootEntityType.TAG, tagId, workspaceMemberId);

    Tag tag = getTag(tagId);
    TagColor old = tag.getColor();

    tag.changeColor(newColor);
    tagRepository.save(tag);

    log.debug("TagService changeColor completed, tagId={}, old={}, new={}", tagId, old, newColor);
    return tagMapper.toDto(tag);
  }

  // ====================== helpers =========================

  private Tag getTag(UUID tagId) {
    return tagRepository
            .findById(tagId)
            .orElseThrow(() -> new NotFoundException("Tag with id=" + tagId + " not found"));
  }
}
