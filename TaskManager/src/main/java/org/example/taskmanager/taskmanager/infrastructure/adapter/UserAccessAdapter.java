package org.example.taskmanager.taskmanager.infrastructure.adapter;

import org.example.taskmanager.taskmanager.domain.port.UserAccessPort;
import org.example.taskmanager.taskmanager.infrastructure.exception.NotFoundException;
import org.example.taskmanager.taskmanager.repository.UserRepository;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class UserAccessAdapter implements UserAccessPort {
  private final UserRepository userRepository;

  public UserAccessAdapter(
          UserRepository userRepository
  ) {
    this.userRepository = userRepository;
  }

  @Override
  public boolean exists(UUID userId) {
    return userRepository.existsById(userId);
  }

  @Override
  public boolean isActive(UUID userId) {
    return userRepository
            .findById(userId)
            .orElseThrow(() -> new NotFoundException("User not found, userId=" + userId))
            .isActive();
  }
}
