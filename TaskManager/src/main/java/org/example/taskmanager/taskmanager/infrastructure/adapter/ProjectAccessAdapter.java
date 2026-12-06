package org.example.taskmanager.taskmanager.infrastructure.adapter;

import org.example.taskmanager.taskmanager.domain.aggregate.Project;
import org.example.taskmanager.taskmanager.domain.enums.ArchiveState;
import org.example.taskmanager.taskmanager.domain.port.ProjectAccessPort;
import org.example.taskmanager.taskmanager.infrastructure.exception.NotFoundException;
import org.example.taskmanager.taskmanager.repository.ProjectRepository;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

@Component
public class ProjectAccessAdapter implements ProjectAccessPort {
  private final ProjectRepository projectRepository;

  public ProjectAccessAdapter(ProjectRepository projectRepository) {
    this.projectRepository = projectRepository;
  }

  @Override
  public boolean exists(UUID projectId) {
    return projectRepository.existsById(projectId);
  }

  @Override
  public boolean isActive(UUID projectId) {
    return getProject(projectId).getArchiveState() == ArchiveState.ACTIVE;
  }


  @Override
  public void requireActive(UUID projectId, String operationName) {
    if (!isActive(projectId)) {
      throw new IllegalStateException("Cannot do " + operationName
              + " because project with id=" + projectId + " is archived");
    }
  }

  @Override
  public List<Project> getProjectsByWorkspaceId(UUID workspaceId) {
    return projectRepository.findAllByWorkspaceId(workspaceId);
  }

  // ====== helpers =======

  private Project getProject(UUID projectId) {
    return projectRepository.findById(projectId)
            .orElseThrow(() -> new NotFoundException("Project not found, projectId=" + projectId));
  }
}
