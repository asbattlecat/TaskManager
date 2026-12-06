package org.example.taskmanager.taskmanager.service;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.extern.slf4j.Slf4j;
import org.example.taskmanager.taskmanager.controller.dto.response.ProjectDto;
import org.example.taskmanager.taskmanager.controller.dto.response.WorkspaceDto;
import org.example.taskmanager.taskmanager.domain.aggregate.Project;
import org.example.taskmanager.taskmanager.domain.aggregate.Workspace;
import org.example.taskmanager.taskmanager.domain.enums.*;
import org.example.taskmanager.taskmanager.domain.port.UserAccessPort;
import org.example.taskmanager.taskmanager.domain.records.CascadeArchiveResult;
import org.example.taskmanager.taskmanager.domain.records.CascadeUnarchiveResult;
import org.example.taskmanager.taskmanager.infrastructure.exception.NotFoundException;
import org.example.taskmanager.taskmanager.mapper.ProjectMapper;
import org.example.taskmanager.taskmanager.mapper.WorkspaceMapper;
import org.example.taskmanager.taskmanager.repository.ProjectRepository;
import org.example.taskmanager.taskmanager.repository.UserRepository;
import org.example.taskmanager.taskmanager.repository.WorkspaceRepository;
import org.example.taskmanager.taskmanager.service.interfaces.CascadeArchiveService;
import org.example.taskmanager.taskmanager.service.interfaces.WorkspaceAccessChecker;
import org.example.taskmanager.taskmanager.service.interfaces.WorkspaceMemberService;
import org.example.taskmanager.taskmanager.service.interfaces.WorkspaceService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@Validated
public class WorkspaceServiceImpl implements WorkspaceService {
  private final WorkspaceAccessChecker workspaceAccessChecker;
  private final WorkspaceMemberService workspaceMemberService;
  private final CascadeArchiveService cascadeArchiveService;
  private final WorkspaceRepository workspaceRepository;
  private final ProjectRepository projectRepository;
  private final WorkspaceMapper workspaceMapper;
  private final UserAccessPort userAccessPort;
  private final ProjectMapper projectMapper;


  public WorkspaceServiceImpl(
          WorkspaceAccessChecker workspaceAccessChecker,
          WorkspaceMemberService workspaceMemberService,
          CascadeArchiveService cascadeArchiveService,
          WorkspaceRepository workspaceRepository,
          ProjectRepository projectRepository,
          WorkspaceMapper workspaceMapper,
          UserAccessPort userAccessPort,
          ProjectMapper projectMapper
  ) {
    this.workspaceAccessChecker = workspaceAccessChecker;
    this.workspaceMemberService = workspaceMemberService;
    this.cascadeArchiveService = cascadeArchiveService;
    this.workspaceRepository = workspaceRepository;
    this.projectRepository = projectRepository;
    this.workspaceMapper = workspaceMapper;
    this.userAccessPort = userAccessPort;
    this.projectMapper = projectMapper;
  }

  @Transactional
  @Override
  public WorkspaceDto create(
          @NotBlank String name,
          String description,
          @NotNull UUID creatorId
  ) {
    log.info("Creating workspace, name={}, description={}, ownerId={}", name, description, creatorId);

    // Правило агрегата: workspace имеет OWNER. Поэтому создаем owner-а
    if (!userAccessPort.exists(creatorId)) {
      throw new NotFoundException("User with id " + creatorId
              + " not found during workspace create operation");
    }

    Workspace workspace = new Workspace(name, description, creatorId);
    workspaceRepository.save(workspace);

    // создателя рабочего пространства делаем OWNER-ом
    workspaceMemberService.create(workspace.getId(), creatorId, WorkspaceRole.OWNER);

    log.debug("WorkspaceService created and saved in database, workspaceId={}", workspace.getId());
    return workspaceMapper.toDto(workspace);
  }

  @Transactional
  @Override
  public WorkspaceDto archive(
          @NotNull UUID workspaceId,
          @NotNull UUID workspaceMemberId
  ) {
    log.info("Workspace archive starts, workspaceId={}", workspaceId);
    workspaceAccessChecker.check(RootEntityType.WORKSPACE, workspaceId, workspaceMemberId);

    Workspace workspace = getWorkspace(workspaceId, "archive");

    workspace.archive(ArchiveReason.USER_ACTION);
    workspaceRepository.save(workspace);
    CascadeArchiveResult result = cascadeArchiveService.archiveByWorkspace(workspaceId, workspaceMemberId);

    log.debug("Workspace archive completed, workspaceId={}, cascaded projects={}, boards={}, tasks={}",
            workspaceId,
            result.projectsArchivedAmount(),
            result.boardsArchivedAmount(),
            result.tasksArchivedAmount()
    );
    return workspaceMapper.toDto(workspace);
  }

  @Transactional
  @Override
  public WorkspaceDto unarchive(
          @NotNull UUID workspaceId,
          @NotNull UUID workspaceMemberId
  ) {
    log.info("Workspace unarchive starts, workspaceId={}", workspaceId);
    workspaceAccessChecker.check(RootEntityType.WORKSPACE, workspaceId, workspaceMemberId);

    Workspace workspace = getWorkspace(workspaceId, "unarchive");

    workspace.unarchive(UnarchiveReason.USER_ACTION);
    workspaceRepository.save(workspace);
    CascadeUnarchiveResult result = cascadeArchiveService.unarchiveByWorkspace(workspaceId, workspaceMemberId);

    log.debug("Workspace unarchive completed, workspaceId={}, cascaded projects={}, boards={}, tasks={}",
            workspaceId,
            result.projectsUnarchived(),
            result.projectsUnarchived(),
            result.projectsUnarchived()
    );
    return workspaceMapper.toDto(workspace);
  }

  // TODO пагинация?
  @Transactional(readOnly = true)
  @Override
  public List<ProjectDto> getProjects(
          @NotNull UUID workspaceId,
          @NotNull UUID workspaceMemberId
  ) {
    workspaceAccessChecker.check(RootEntityType.WORKSPACE, workspaceId, workspaceMemberId);

    Workspace workspace = getWorkspace(workspaceId, "getProjects");
    isWorkspaceActive(workspace, "getProjects");
    
    List<Project> projects = projectRepository.findAllByWorkspaceId(workspaceId);

    log.debug("WorkspaceService getProjects operation completed, workspaceId={}", workspaceId);
    return projects.stream().map(projectMapper::toDto).toList();
  }

  @Transactional
  @Override
  public WorkspaceDto changeName(
          @NotNull UUID workspaceId,
          @NotBlank String newName,
          @NotNull UUID workspaceMemberId
  ) {
    workspaceAccessChecker.check(RootEntityType.WORKSPACE, workspaceId, workspaceMemberId);

    Workspace workspace = getWorkspace(workspaceId, "changeName");

    workspace.changeName(newName);
    workspaceRepository.save(workspace);

    log.debug("WorkspaceService changeName operation completed, workspaceId={}, newName={}", workspaceId, newName);
    return workspaceMapper.toDto(workspace);
  }

  @Transactional
  @Override
  public WorkspaceDto changeDescription(
          @NotNull UUID workspaceId,
          String newDescription,
          @NotNull UUID workspaceMemberId
  ) {
    workspaceAccessChecker.check(RootEntityType.WORKSPACE, workspaceId, workspaceMemberId);

    Workspace workspace = getWorkspace(workspaceId, "changeDescription");

    workspace.changeDescription(newDescription);
    workspaceRepository.save(workspace);

    log.debug("WorkspaceService changeDescription operation completed, workspaceId={}, newDescription={}",
            workspaceId, newDescription);
    return workspaceMapper.toDto(workspace);
  }

  // ================ helpers ===================

  private Workspace getWorkspace(UUID workspaceId, String operationName) {
    return workspaceRepository
            .findById(workspaceId)
            .orElseThrow(() -> {
              log.error("Workspace not found, id={}, operationName={}", workspaceId, operationName);
              return new NotFoundException("Workspace with id "
                      + workspaceId + " not found during " + operationName + "operation");
            });
  }

  private void isWorkspaceActive(Workspace workspace, String operationName) {
    if (workspace.getArchiveState() != ArchiveState.ACTIVE) {
      log.error("Cannot do {} because workspace is archived, id={}", operationName, workspace.getId());
      throw new IllegalStateException("Cannot do " + operationName
              + " operation because workspace with id " + workspace.getId() + " is archived");
    }
  }
}
