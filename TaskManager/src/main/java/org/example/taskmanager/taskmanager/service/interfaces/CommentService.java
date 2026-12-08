package org.example.taskmanager.taskmanager.service.interfaces;

import org.example.taskmanager.taskmanager.controller.dto.response.CommentDto;

import java.util.UUID;

public interface CommentService {
  CommentDto create(UUID taskId, UUID authorMemberId, String content);
  CommentDto delete(UUID commentId, UUID workspaceMemberId);
  CommentDto changeContent(UUID commentId, String newContent, UUID workspaceMemberId);
}
