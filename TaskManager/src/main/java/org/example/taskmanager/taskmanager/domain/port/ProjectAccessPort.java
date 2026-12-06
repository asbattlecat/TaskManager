package org.example.taskmanager.taskmanager.domain.port;

import org.example.taskmanager.taskmanager.domain.aggregate.Project;
import org.example.taskmanager.taskmanager.infrastructure.exception.NotFoundException;

import java.util.List;
import java.util.UUID;

public interface ProjectAccessPort {

  /**
   * Метод для проверки существования Project
   * @param projectId project ID (UUID)
   * @return true - project существует, false - project не существует
   */
  boolean exists(UUID projectId);

  /**
   * Метод для проверки активности Project
   * @param projectId project ID (UUID)
   * @return true - project активен, false - project не активен
   * @throws NotFoundException в случае несуществования Project по указанному ID
   */
  boolean isActive(UUID projectId);

  /**
   * Метод-фильтр, требующий, чтобы Project по указанному ID был активным
   * @param projectId project ID (UUID)
   * @throws NotFoundException в случае несуществования Project по указанному ID
   * @throws IllegalStateException в случае нахождения Project в состоянии Archived
   */
  void requireActive(UUID projectId, String operationName);

  List<Project> getProjectsByWorkspaceId(UUID workspaceId);
}
