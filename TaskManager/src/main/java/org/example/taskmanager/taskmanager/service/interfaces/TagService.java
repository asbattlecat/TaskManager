package org.example.taskmanager.taskmanager.service.interfaces;

import org.example.taskmanager.taskmanager.controller.dto.response.TagDto;
import org.example.taskmanager.taskmanager.domain.enums.TagColor;

import java.util.UUID;

public interface TagService {
  TagDto create(UUID workspaceId, String name, TagColor color, UUID creatorMemberId);
  TagDto delete(UUID tagId, UUID workspaceMemberId);
  TagDto changeName(UUID tagId, String newName, UUID workspaceMemberId);
  TagDto changeColor(UUID tagId, TagColor newColor, UUID workspaceMemberId);
}
