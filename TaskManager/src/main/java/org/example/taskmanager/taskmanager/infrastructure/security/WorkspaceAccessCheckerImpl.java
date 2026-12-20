package org.example.taskmanager.taskmanager.infrastructure.security;

import lombok.extern.slf4j.Slf4j;
import org.example.taskmanager.taskmanager.domain.aggregate.*;
import org.example.taskmanager.taskmanager.domain.entity.Comment;
import org.example.taskmanager.taskmanager.domain.entity.Tag;
import org.example.taskmanager.taskmanager.domain.enums.ArchiveState;
import org.example.taskmanager.taskmanager.domain.enums.RootEntityType;
import org.example.taskmanager.taskmanager.domain.enums.WorkspaceMemberState;
import org.example.taskmanager.taskmanager.infrastructure.exception.AccessDeniedException;
import org.example.taskmanager.taskmanager.infrastructure.exception.NotFoundException;
import org.example.taskmanager.taskmanager.repository.*;
import org.example.taskmanager.taskmanager.service.interfaces.WorkspaceAccessChecker;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Slf4j
@Service
public class WorkspaceAccessCheckerImpl implements WorkspaceAccessChecker {
  private final WorkspaceMemberRepository workspaceMemberRepository;

  private final WorkspaceRepository workspaceRepository;
  private final ProjectRepository projectRepository;
  private final CommentRepository commentRepository;
  private final BoardRepository boardRepository;
  private final TaskRepository taskRepository;
  private final TagRepository tagRepository;

  public  WorkspaceAccessCheckerImpl(
          WorkspaceMemberRepository workspaceMemberRepository,
          WorkspaceRepository workspaceRepository,
          ProjectRepository projectRepository,
          CommentRepository commentRepository,
          BoardRepository boardRepository,
          TaskRepository taskRepository,
          TagRepository tagRepository
  ) {
    this.workspaceMemberRepository = workspaceMemberRepository;
    this.workspaceRepository = workspaceRepository;
    this.projectRepository = projectRepository;
    this.commentRepository = commentRepository;
    this.boardRepository = boardRepository;
    this.taskRepository = taskRepository;
    this.tagRepository = tagRepository;
  }

  /**
   * Проверка прав доступа указанного(ых) WorkspaceMember(s) к Workspace по rootEntityId
   * @param rootEntityType тип переданной сущности (Board/Project/Workspace)
   * @param rootEntityId ID of RootEntity (UUID)
   * @param workspaceMemberIds IDs of WorkspaceMembers (UUID)
   */

  @Override
  public void checkMembersPartOfWorkspace(
          RootEntityType rootEntityType,
          UUID rootEntityId,
          UUID... workspaceMemberIds
  ) {
    try {
      UUID workspaceId = getWorkspaceId(rootEntityId, rootEntityType);
//      requireWorkspaceActive(workspaceId);

      for (UUID id : workspaceMemberIds) {
        WorkspaceMember member = getMember(id);
//        requireMemberActive(member);
        requireMemberPartOfWorkspace(member, workspaceId);
      }

    } catch (NotFoundException | IllegalStateException e) {
      log.warn("Access denied: rootEntityType={}, rootEntityId={}, reason={}, workspaceMemberIds={}",
              rootEntityType, rootEntityId, e.getMessage(), workspaceMemberIds);
      throw new AccessDeniedException("Access denied", e);
    }
  }

  // ========== helpers ===============

  private UUID getWorkspaceId(UUID rootEntityId, RootEntityType rootEntityType) {
    UUID workspaceId;

    workspaceId = switch (rootEntityType) {
      case WORKSPACE ->
              rootEntityId;

      case PROJECT ->
              getWorkspaceIdByProject(rootEntityId);

      case BOARD ->
              getWorkspaceIdByBoard(rootEntityId);

      case TASK ->
              getWorkspaceIdByTask(rootEntityId);

      case TAG ->
              getWorkspaceIdByTag(rootEntityId);

      case COMMENT ->
              getWorkspaceIdByComment(rootEntityId);
    };

    return workspaceId;
  }

  private Project getProject(UUID projectId) {
    Project project = projectRepository.findById(projectId)
            .orElseThrow(() -> {
              log.error("Project not found, id={}", projectId);
              return new NotFoundException("Project not found, id=" + projectId);
            });
//    requireProjectActive(project);

    return project;
  }

  private Board getBoard(UUID boardId) {
    Board board = boardRepository.findById(boardId)
            .orElseThrow(() -> {
              log.error("Board not found, id={}", boardId);
              return new NotFoundException("Board not found, id=" + boardId);
            });
//    requireBoardActive(board);

    return board;
  }

  private Task getTask(UUID taskId) {
    Task task = taskRepository.findById(taskId)
            .orElseThrow(() -> {
              log.error("Task not found, id={}", taskId);
              return new NotFoundException("Task not found, id=" + taskId);
            });
//    requireTaskActive(task);

    return task;
  }

  private Tag getTag(UUID tagId) {
    return tagRepository.findById(tagId)
            .orElseThrow(() -> {
              log.error("Tag not found, id={}", tagId);
              return new NotFoundException("Tag not found, id=" + tagId);
            });
  }

  private Comment getComment(UUID commentId) {
    return commentRepository.findById(commentId)
            .orElseThrow(() -> {
              log.error("Comment not found, id={}", commentId);
              return new NotFoundException("Comment not found, id=" + commentId);
            });
  }

  private UUID getWorkspaceIdByProject(UUID projectId) {
    Project project = getProject(projectId);
    return project.getWorkspaceId();
  }

  private UUID getWorkspaceIdByBoard(UUID boardId) {
    Board board = getBoard(boardId);
    Project project = getProject(board.getProjectId());
    return project.getWorkspaceId();
  }

  private UUID getWorkspaceIdByTask(UUID taskId) {
    Task task = getTask(taskId);
    Board board = getBoard(task.getBoardId());
    Project project = getProject(board.getProjectId());
    return project.getWorkspaceId();
  }

  private UUID getWorkspaceIdByTag(UUID tagId) {
    Tag tag = getTag(tagId);
    return tag.getWorkspaceId();
  }

  private UUID getWorkspaceIdByComment(UUID commentId) {
    Comment comment = getComment(commentId);
    return getWorkspaceIdByTask(comment.getTaskId());
  }

  private WorkspaceMember getMember(UUID workspaceMemberId) {
    return workspaceMemberRepository.findById(workspaceMemberId)
            .orElseThrow(() -> {
              log.error("WorkspaceMember not found, id={}", workspaceMemberId);
              return new NotFoundException("Workspace member not found, id=" + workspaceMemberId);
            });
  }

//  private void requireWorkspaceActive(UUID workspaceId) {
//    Workspace workspace = workspaceRepository.findById(workspaceId)
//            .orElseThrow(() -> new NotFoundException("Workspace not found, id=" + workspaceId));
//
//    if (workspace.getArchiveState() != ArchiveState.ACTIVE)
//      throw new IllegalStateException("Workspace with id=" + workspaceId + " is archived");
//  }
//
//  private void requireTaskActive(Task task) {
//    if (task.getArchiveState() != ArchiveState.ACTIVE) {
//      throw new IllegalStateException("Task with id=" + task.getId() + " is archived");
//    }
//  }
//
//  private void requireBoardActive(Board board) {
//    if (board.getArchiveState() != ArchiveState.ACTIVE) {
//      throw new IllegalStateException("Board with id=" + board.getId() + " is archived");
//    }
//  }
//
//  private void requireProjectActive(Project project) {
//    if (project.getArchiveState() != ArchiveState.ACTIVE) {
//      throw new IllegalStateException("Project with id=" + project.getId() + " is archived");
//    }
//  }
//
//  private void requireMemberActive(WorkspaceMember member) {
//    if (member.getState() != WorkspaceMemberState.ACTIVE) {
//      throw new IllegalStateException("WorkspaceMember with id=" + member.getId() + " is archived");
//    }
//  }

  private void requireMemberPartOfWorkspace(WorkspaceMember member, UUID workspaceId) {
    if (!member.getWorkspaceId().equals(workspaceId)) {
      throw new AccessDeniedException("Workspace member is not part of this workspace");
    }
  }
}
