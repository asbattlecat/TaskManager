package org.example.taskmanager.taskmanager.service.interfaces;

import org.example.taskmanager.taskmanager.domain.enums.RootEntityType;

import java.util.UUID;

/**
 * Многофункциональный интерфейс для проверки доступа пользователей
 * к Workspace и сущностям более низкого уровня (Project, Board, Task).
 * Также проводится проверка пользователя на наличие активного статуса, плюс
 * проверяется активность Workspace/Project/Board/Task
 */
public interface WorkspaceAccessChecker {

  /**
   * Проверка прав доступа указанного(ых) WorkspaceMember(s) к Workspace по rootEntityId,
   * проверка пользователя на статус (должен быть активен).
   * @param rootEntityType тип id переданной сущности (Board/Project/Workspace)
   * @param rootEntityId ID of RootEntity (UUID)
   * @param workspaceMemberIds IDs of WorkspaceMembers (UUID)
   */
  void checkMembersPartOfWorkspace(
          RootEntityType rootEntityType,
          UUID rootEntityId,
          UUID... workspaceMemberIds);


}
