package org.example.taskmanager.taskmanager.service;

import lombok.extern.slf4j.Slf4j;
import org.example.taskmanager.taskmanager.controller.dto.response.CommentDto;
import org.example.taskmanager.taskmanager.domain.entity.Comment;
import org.example.taskmanager.taskmanager.domain.enums.RootEntityType;
import org.example.taskmanager.taskmanager.infrastructure.exception.NotFoundException;
import org.example.taskmanager.taskmanager.mapper.CommentMapper;
import org.example.taskmanager.taskmanager.repository.CommentRepository;
import org.example.taskmanager.taskmanager.service.interfaces.CommentService;
import org.example.taskmanager.taskmanager.service.interfaces.WorkspaceAccessChecker;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Slf4j
@Service
public class CommentServiceImpl implements CommentService {
  private final WorkspaceAccessChecker workspaceAccessChecker;
  private final CommentRepository commentRepository;
  private final CommentMapper commentMapper;

  public CommentServiceImpl(
          WorkspaceAccessChecker workspaceAccessChecker,
          CommentRepository commentRepository,
          CommentMapper commentMapper
  ) {
    this.workspaceAccessChecker = workspaceAccessChecker;
    this.commentRepository = commentRepository;
    this.commentMapper = commentMapper;
  }

  @Override
  public CommentDto create(UUID taskId, UUID authorMemberId, String content) {
    log.info("Creating Comment, taskId={}, authorMemberId={}, content={}",
            taskId, authorMemberId, content);

    // тут проверяется существование и активность Task/Board/Project/Workspace
    // если че выкинет ДОСТУП ЗАПРЕЩЕН исключение
    workspaceAccessChecker.checkMembersPartOfWorkspace(RootEntityType.TASK, taskId, authorMemberId);

    Comment comment = new Comment(taskId, authorMemberId, content);
    commentRepository.save(comment);

    log.debug("Comment created and saved in database, id={}", comment.getId());
    return commentMapper.toDto(comment);
  }

  @Override
  public CommentDto delete(UUID commentId, UUID workspaceMemberId) {
    workspaceAccessChecker.checkMembersPartOfWorkspace(RootEntityType.COMMENT, commentId, workspaceMemberId);

    Comment comment = getComment(commentId, "delete");
    commentRepository.delete(comment);

    log.debug("CommentService delete completed, id={}", commentId);
    return commentMapper.toDto(comment);
  }

  @Override
  public CommentDto changeContent(UUID commentId, String newContent, UUID workspaceMemberId) {
    workspaceAccessChecker.checkMembersPartOfWorkspace(RootEntityType.COMMENT, commentId, workspaceMemberId);

    Comment comment = getComment(commentId, "changeContent");
    String old = comment.getContent();
    comment.changeContent(newContent);

    commentRepository.save(comment);

    log.debug("CommentService changeContent completed, id={}, old={}, new={}", commentId, old, newContent);
    return commentMapper.toDto(comment);
  }

  // ============== helpers ================

  private Comment getComment(UUID commentId, String methodName) {
    return commentRepository
            .findById(commentId)
            .orElseThrow(() -> new NotFoundException("Comment with id="
                    + commentId + " not found during " + methodName + " operation"));
  }
}
