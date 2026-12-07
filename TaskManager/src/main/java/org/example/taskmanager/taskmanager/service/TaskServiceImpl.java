package org.example.taskmanager.taskmanager.service;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.extern.slf4j.Slf4j;
import org.example.taskmanager.taskmanager.controller.dto.response.AuditEntityDto;
import org.example.taskmanager.taskmanager.controller.dto.response.CommentDto;
import org.example.taskmanager.taskmanager.controller.dto.response.TagDto;
import org.example.taskmanager.taskmanager.controller.dto.response.TaskDto;
import org.example.taskmanager.taskmanager.domain.aggregate.Task;
import org.example.taskmanager.taskmanager.domain.entity.*;
import org.example.taskmanager.taskmanager.domain.enums.*;
import org.example.taskmanager.taskmanager.domain.port.BoardAccessPort;
import org.example.taskmanager.taskmanager.infrastructure.event.DomainEventPublisher;
import org.example.taskmanager.taskmanager.infrastructure.exception.NotFoundException;
import org.example.taskmanager.taskmanager.infrastructure.specification.TaskSpecification;
import org.example.taskmanager.taskmanager.mapper.CommentMapper;
import org.example.taskmanager.taskmanager.mapper.TagMapper;
import org.example.taskmanager.taskmanager.service.interfaces.AuditEntityService;
import org.example.taskmanager.taskmanager.service.interfaces.WorkspaceAccessChecker;
import org.example.taskmanager.taskmanager.mapper.TaskMapper;
import org.example.taskmanager.taskmanager.repository.*;
import org.example.taskmanager.taskmanager.service.interfaces.TaskService;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Slf4j
@Service
@Validated
public class TaskServiceImpl implements TaskService {
  private final WorkspaceAccessChecker workspaceAccessChecker;
  private final DomainEventPublisher domainEventPublisher;
  private final AuditEntityService auditEntityService;
  private final BoardAccessPort boardAccessPort;
  private final TaskRepository taskRepository;
  private final CommentMapper commentMapper;
  private final TaskMapper taskMapper;
  private final TagMapper tagMapper;

  public TaskServiceImpl(
          WorkspaceAccessChecker workspaceAccessChecker,
          DomainEventPublisher domainEventPublisher,
          AuditEntityService auditEntityService,
          BoardAccessPort boardAccessPort,
          TaskRepository taskRepository,
          CommentMapper commentMapper,
          TaskMapper taskMapper,
          TagMapper tagMapper
  ) {
    this.workspaceAccessChecker = workspaceAccessChecker;
    this.domainEventPublisher = domainEventPublisher;
    this.auditEntityService = auditEntityService;
    this.boardAccessPort = boardAccessPort;
    this.taskRepository = taskRepository;
    this.commentMapper = commentMapper;
    this.taskMapper = taskMapper;
    this.tagMapper = tagMapper;
  }

  @Transactional
  @Override
  public TaskDto create(
          @NotNull UUID boardId,
          UUID columnId,
          @NotBlank String name,
          String description,
          @NotNull TaskPriority priority,
          UUID assigneeMemberId,
          @NotNull UUID creatorMemberId,
          Instant deadline
  ) {
    log.info("Creating task, boardId={}, name={}, priority={}, creatorMemberId={}",
            boardId, name, priority, creatorMemberId);

    // ==================== проверка входных данных =================
    if (assigneeMemberId == null || Objects.equals(creatorMemberId, assigneeMemberId)) {
      workspaceAccessChecker.check(RootEntityType.BOARD, boardId, creatorMemberId);
    } else {
      workspaceAccessChecker.check(RootEntityType.BOARD, boardId, creatorMemberId, assigneeMemberId);
    }

    // значит это kanban доска
    boolean isKanban = boardAccessPort.isBoardKanban(boardId);
    if (isKanban) {
      if (columnId == null) {
        throw new IllegalArgumentException("columnId is required for KANBAN board");
      }
      boardAccessPort.requireColumnOfBoard(boardId, columnId);
    } else if (columnId != null) {
      throw new IllegalArgumentException("columnId is not allowed for non-KANBAN board");
    }
    // ==================== проверка end =================

    Task task = new Task(boardId, columnId, name, description, TaskStatus.TODO, priority,
            assigneeMemberId, creatorMemberId, deadline);
    taskRepository.save(task);

    log.debug("Task created and saved in database, taskId={}", task.getId());
    return taskMapper.toDto(task);
  }

  // ============================= архивация/разархивация ==============================

  @Transactional
  @Override
  public TaskDto archive(
          @NotNull UUID taskId,
          @NotNull UUID workspaceMemberId
  ) {
    log.info("Task archive operation starts, taskId={}", taskId);
    workspaceAccessChecker.check(RootEntityType.TASK, taskId, workspaceMemberId);

    Task task = getTask(taskId, "archive");
    
    ArchiveState oldValue = task.getArchiveState();
    task.archive(ArchiveReason.USER_ACTION);
    taskRepository.save(task);

    auditEntityService.create(
            taskId,
            workspaceMemberId,
            "archiveState",
            String.valueOf(oldValue),
            String.valueOf(task.getArchiveState())
    );
    publish(task);

    log.debug("TaskService archive operation completed, taskId={}", taskId);
    return taskMapper.toDto(task);
  }

  @Transactional
  @Override
  public TaskDto unarchive(
          @NotNull UUID taskId,
          @NotNull UUID workspaceMemberId
  ) {
    log.info("Board unarchive starts, taskId={}", taskId);
    workspaceAccessChecker.check(RootEntityType.TASK, taskId, workspaceMemberId);

    Task task = getTask(taskId, "unarchive");

    ArchiveState oldValue = task.getArchiveState();
    task.unarchive(UnarchiveReason.USER_ACTION);
    taskRepository.save(task);

    auditEntityService.create(
            taskId,
            workspaceMemberId,
            "archiveState",
            String.valueOf(oldValue),
            String.valueOf(task.getArchiveState())
    );
    publish(task);

    log.debug("TaskService unarchive completed, taskId={}", taskId);
    return taskMapper.toDto(task);
  }

  // ============================= изменение полей ==============================

  @Transactional
  @Override
  public TaskDto changeName(
          @NotNull UUID taskId,
          @NotBlank String newName,
          @NotNull UUID workspaceMemberId
  ) {
    workspaceAccessChecker.check(RootEntityType.TASK, taskId, workspaceMemberId);

    Task task = getTask(taskId, "changeName");

    if (!Objects.equals(task.getName(), newName)) {
      String old = task.getName();
      task.changeName(newName);
      taskRepository.save(task);

      auditEntityService.create(
              taskId,
              workspaceMemberId,
              "name",
              old,
              newName
      );
    }

    log.debug("TaskService changeName completed, taskId={}, newName={}, workspaceMemberId={}",
            taskId, newName, workspaceMemberId);
    return taskMapper.toDto(task);
  }

  @Transactional
  @Override
  public TaskDto changeDescription(
          @NotNull UUID taskId,
          @NotNull String newDescription,
          @NotNull UUID workspaceMemberId
  ) {
    workspaceAccessChecker.check(RootEntityType.TASK, taskId, workspaceMemberId);

    Task task = getTask(taskId, "changeDescription");

    if (!Objects.equals(task.getDescription(), newDescription)) {
      String old = task.getDescription();
      task.changeDescription(newDescription);
      taskRepository.save(task);

      auditEntityService.create(
              taskId,
              workspaceMemberId,
              "description",
              old,
              newDescription
      );
    }

    log.debug("TaskService changeDescription completed, taskId={}, newDescription={}, workspaceMemberId={}",
            taskId, newDescription, workspaceMemberId);
    return taskMapper.toDto(task);
  }

  @Transactional
  @Override
  public TaskDto changePriority(
          @NotNull UUID taskId,
          @NotNull TaskPriority newPriority,
          @NotNull UUID workspaceMemberId
  ) {
    workspaceAccessChecker.check(RootEntityType.TASK, taskId, workspaceMemberId);

    Task task = getTask(taskId, "changePriority");

    if (!Objects.equals(task.getPriority(), newPriority)) {
      TaskPriority old = task.getPriority();
      task.changePriority(newPriority);
      taskRepository.save(task);

      auditEntityService.create(
              taskId,
              workspaceMemberId,
              "priority",
              String.valueOf(old),
              String.valueOf(newPriority)
      );
    }

    log.debug("TaskService changePriority completed, taskId={}, newPriority={}, workspaceMemberId={}",
            taskId, newPriority, workspaceMemberId);
    return taskMapper.toDto(task);
  }

  @Transactional
  @Override
  public TaskDto changeColumnId(
          @NotNull UUID taskId,
          @NotNull UUID newColumnId,
          @NotNull UUID workspaceMemberId
  ) {
    workspaceAccessChecker.check(RootEntityType.TASK, taskId, workspaceMemberId);

    Task task = getTask(taskId, "changeColumnId");

    boardAccessPort.requireKanban(task.getBoardId(), "changeColumnId");

    if (!Objects.equals(task.getColumnId(), newColumnId)) {
      // новая колонка часть того же board
      boardAccessPort.requireColumnOfBoard(task.getBoardId(), newColumnId);

      UUID old = task.getColumnId();
      task.changeColumnId(newColumnId);
      taskRepository.save(task);

      auditEntityService.create(
              taskId,
              workspaceMemberId,
              "columnId",
              String.valueOf(old),
              String.valueOf(newColumnId)
      );
    }

    log.debug("TaskService changeColumn completed, taskId={}, newColumnId={}, workspaceMemberId={}",
            taskId, newColumnId, workspaceMemberId);
    return taskMapper.toDto(task);
  }

  @Transactional
  @Override
  public TaskDto changeDeadline(
          @NotNull UUID taskId,
          Instant newDeadline,
          @NotNull UUID workspaceMemberId
  ) {
    workspaceAccessChecker.check(RootEntityType.TASK, taskId, workspaceMemberId);

    Task task = getTask(taskId, "changeDeadline");

    if (!Objects.equals(task.getDeadline(), newDeadline)) {
      Instant old = task.getDeadline();
      task.changeDeadline(newDeadline);
      taskRepository.save(task);

      auditEntityService.create(
              taskId,
              workspaceMemberId,
              "deadline",
              String.valueOf(old),
              String.valueOf(newDeadline)
      );
    }

    log.debug("TaskService changeDeadline completed, taskId={}, newDeadline={}, workspaceMemberId={}",
            taskId, newDeadline, workspaceMemberId);
    return taskMapper.toDto(task);
  }

  @Transactional
  @Override
  public TaskDto changeStatus(
          @NotNull UUID taskId,
          @NotNull TaskStatus newStatus,
          @NotNull UUID workspaceMemberId
  ) {
    log.info("TaskService changeStatus starts, taskId={}, newStatus={}, workspaceMemberId={}",
            taskId, newStatus, workspaceMemberId);
    workspaceAccessChecker.check(RootEntityType.TASK, taskId, workspaceMemberId);

    Task task = getTask(taskId, "changeStatus");

    if (task.getStatus() != newStatus) {
      TaskStatus old = task.getStatus();
      task.changeStatus(newStatus);
      taskRepository.save(task);

      auditEntityService.create(
              taskId,
              workspaceMemberId,
              "status",
              String.valueOf(old),
              String.valueOf(newStatus)
      );
    }

    log.debug("TaskService changeStatus completed, taskId={}, newStatus={}, workspaceMemberId={}",
            taskId, newStatus, workspaceMemberId);
    return taskMapper.toDto(task);
  }

  @Transactional
  @Override
  public TaskDto changeAssigneeId(
          @NotNull UUID taskId,
          UUID newAssigneeId,
          @NotNull UUID workspaceMemberId
  ) {
    log.info("TaskService setAssignee starts, taskId={}, workspaceMemberId={}, workspaceMemberId={}",
            taskId, newAssigneeId, workspaceMemberId);
    if (Objects.equals(newAssigneeId, workspaceMemberId) || newAssigneeId == null) {
      workspaceAccessChecker.check(RootEntityType.TASK, taskId, workspaceMemberId);
    } else {
      workspaceAccessChecker.check(RootEntityType.TASK, taskId, newAssigneeId, workspaceMemberId);
    }

    Task task = getTask(taskId, "changeAssigneeId");

    if (!Objects.equals(task.getAssigneeId(), newAssigneeId)) {
      UUID old = task.getAssigneeId();
      task.changeAssigneeId(newAssigneeId);
      taskRepository.save(task);

      auditEntityService.create(
              taskId,
              workspaceMemberId,
              "assignee",
              String.valueOf(old),
              String.valueOf(newAssigneeId)
      );
    }

    log.debug("TaskService setAssignee completed, taskId={}, newAssigneeId={}, workspaceMemberId={}",
            taskId, newAssigneeId, workspaceMemberId);
    return taskMapper.toDto(task);
  }

  @Transactional
  @Override
  public CommentDto addComment(
          @NotNull UUID taskId,
          @NotNull UUID workspaceMemberId,
          @NotBlank String content
  ) {
    workspaceAccessChecker.check(RootEntityType.TASK, taskId, workspaceMemberId);

    Task task = getTask(taskId, "addComment");

    Comment comment = task.addComment(workspaceMemberId, content);
    taskRepository.save(task);

    auditEntityService.create(
            taskId,
            workspaceMemberId,
            "comments",
            null,
            content
    );

    log.debug("TaskService addComment completed, taskId={}, workspaceMemberId={}, content={}",
            taskId, workspaceMemberId, content);
    return commentMapper.toDto(comment);
  }

  @Transactional
  @Override
  public TagDto addTag(
          @NotNull UUID taskId,
          @NotBlank String name,
          @NotNull TagColor color,
          @NotNull UUID workspaceMemberId
  ) {
    workspaceAccessChecker.check(RootEntityType.TASK, taskId, workspaceMemberId);

    Task task = getTask(taskId, "addTag");

    Tag tag = task.addTag(name, color);
    taskRepository.save(task);

    auditEntityService.create(
            taskId,
            workspaceMemberId,
            "tags",
            null,
            name
    );

    log.debug("TaskService addTag completed, taskId={}, name={}, color={}, workspaceMemberId={}",
            taskId, name, color, workspaceMemberId);
    return tagMapper.toDto(tag);
  }

  // TODO добавить пагинацию
  // TODO изменить фильтрацию по Tag (разобраться как работать со внутренней сущностью)
  @Transactional(readOnly = true)
  @Override
  public List<TaskDto> filter(
          @NotNull UUID boardId,
          TaskStatus status,
          UUID assigneeId,
          String tagName,
          @NotNull UUID workspaceMemberId
  ) {
    if (assigneeId != null) {
      workspaceAccessChecker.check(RootEntityType.BOARD, boardId, workspaceMemberId, assigneeId);
    } else {
      workspaceAccessChecker.check(RootEntityType.BOARD, boardId, workspaceMemberId);
    }

    Specification<Task> spec = Specification.unrestricted();

    spec = spec.and(TaskSpecification.boardContains(boardId));
    if (status != null) spec = spec.and(TaskSpecification.statusContains(status));
    if (assigneeId != null) spec = spec.and(TaskSpecification.assigneeContains(assigneeId));
    if (tagName != null) spec = spec.and(TaskSpecification.tagContains(tagName));

    List<Task> tasks = taskRepository.findAll(spec);

    log.info("TaskService filter completed, boardId={}, status={}, assigneeId={}, tagName={}",
            boardId, status, assigneeId, tagName);
    return tasks.stream().map(taskMapper::toDto).toList();
  }

  // TODO добавить пагинацию
  @Transactional(readOnly = true)
  @Override
  public List<AuditEntityDto> getTaskChangesHistory(@NotNull UUID taskId, @NotNull UUID workspaceMemberId) {
    workspaceAccessChecker.check(RootEntityType.TASK, taskId, workspaceMemberId);

    return auditEntityService.getTaskChangesHistory(taskId);
  }

  // ====================== helpers ===================

  private Task getTask(UUID taskId, String operationName) {
    return taskRepository
            .findById(taskId)
            .orElseThrow(() -> new NotFoundException("Task with id " + taskId
                    + " not found during " + operationName + "operation"));
  }

  private void publish(Task task) {
    task.getEvents().forEach(domainEventPublisher::publish);
    task.clearEvents();
  }
}
