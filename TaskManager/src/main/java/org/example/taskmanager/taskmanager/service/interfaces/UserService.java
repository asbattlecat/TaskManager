package org.example.taskmanager.taskmanager.service.interfaces;

import org.example.taskmanager.taskmanager.controller.dto.response.UserDto;

import java.util.UUID;

public interface UserService {
  UserDto create(String name, String email, String password);
  UserDto changeName(UUID userId, String newName, UUID changerUserId);
  UserDto changeEmail(UUID userId, String newEmail, UUID changerUserId);
  UserDto updatePassword(UUID userId, String oldPassword, String newPassword, UUID changerUserId);
  UserDto activate(UUID userId, UUID changerUserId);
  UserDto deactivate(UUID userId, UUID changerUserId);
  UserDto delete(UUID userId, UUID changerUserId);
  UserDto getById(UUID userId);
  UserDto getByEmail(String email);
}
