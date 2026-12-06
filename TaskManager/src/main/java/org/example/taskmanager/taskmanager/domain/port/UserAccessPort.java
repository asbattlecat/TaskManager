package org.example.taskmanager.taskmanager.domain.port;

import java.util.UUID;

public interface UserAccessPort {
  boolean exists(UUID userId);
  boolean isActive(UUID userId);
}
