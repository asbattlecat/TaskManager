package org.example.taskmanager.taskmanager.service;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.extern.slf4j.Slf4j;
import org.example.taskmanager.taskmanager.controller.dto.response.UserDto;
import org.example.taskmanager.taskmanager.domain.entity.User;
import org.example.taskmanager.taskmanager.domain.enums.PlatformRole;
import org.example.taskmanager.taskmanager.domain.enums.WorkspaceRole;
import org.example.taskmanager.taskmanager.infrastructure.event.DomainEventPublisher;
import org.example.taskmanager.taskmanager.infrastructure.exception.*;
import org.example.taskmanager.taskmanager.infrastructure.security.PasswordHasher;
import org.example.taskmanager.taskmanager.mapper.UserMapper;
import org.example.taskmanager.taskmanager.repository.UserRepository;
import org.example.taskmanager.taskmanager.repository.WorkspaceMemberRepository;
import org.example.taskmanager.taskmanager.service.interfaces.UserService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.UUID;

/**
 * changerId берется из SecurityContext
 */
@Slf4j
@Service
@Validated
public class UserServiceImpl implements UserService {
  private final WorkspaceMemberRepository workspaceMemberRepository;
  private final DomainEventPublisher domainEventPublisher;
  private final UserRepository userRepository;
  private final PasswordHasher passwordHasher;
  private final UserMapper userMapper;

  public UserServiceImpl(
          WorkspaceMemberRepository workspaceMemberRepository,
          DomainEventPublisher domainEventPublisher,
          UserRepository userRepository,
          PasswordHasher passwordHasher,
          UserMapper userMapper
  ) {
    this.workspaceMemberRepository = workspaceMemberRepository;
    this.domainEventPublisher = domainEventPublisher;
    this.userRepository = userRepository;
    this.passwordHasher = passwordHasher;
    this.userMapper = userMapper;
  }

  @Transactional
  @Override
  public UserDto create(
          @NotBlank String name,
          @NotBlank String email,
          @NotBlank String password
  ) {
    log.info("Creating user, name={}, email={}", name, email);

    if (userRepository.existsByEmail(email)) {
      throw new AlreadyExistsException("User with email " + email + " already exists");
    }

    String hashedPassword = passwordHasher.encode(password);
    User user = new User(name, email, hashedPassword, true);
    userRepository.save(user);

    log.debug("User created, userId={}", user.getId());
    return userMapper.toDto(user);
  }

  @Transactional
  @Override
  public UserDto changeName(
          @NotNull UUID userId,
          @NotBlank String newName,
          @NotNull UUID changerUserId
  ) {
    superadminOrTheSameUserRequire(userId, changerUserId);

    User user = getUser(userId);

    user.changeName(newName);
    userRepository.save(user);

    log.debug("UserService changeName completed, id={}", userId);
    return userMapper.toDto(user);
  }

  @Transactional
  @Override
  public UserDto changeEmail(
          @NotNull UUID userId,
          @NotBlank String newEmail,
          @NotNull UUID changerUserId
  ) {
    superadminOrTheSameUserRequire(userId, changerUserId);

    User user = getUser(userId);

    user.changeEmail(newEmail);
    userRepository.save(user);

    log.debug("UserService changeEmail completed, id={}", userId);
    return userMapper.toDto(user);
  }

  @Transactional
  @Override
  public UserDto updatePassword(
          @NotNull UUID userId,
          @NotBlank String oldPassword,
          @NotBlank String newPassword,
          @NotNull UUID changerUserId
  ) {
    superadminOrTheSameUserRequire(userId, changerUserId);

    User user = getUser(userId);

    if (!passwordHasher.matches(oldPassword, user.getHashedPassword())) {
      throw new InvalidCredentialsException("Invalid credentials");
    }

    String hashedNewPassword = passwordHasher.encode(newPassword);

    user.changePassword(hashedNewPassword);
    userRepository.save(user);

    log.debug("UserService updatePassword completed, userId={}", userId);
    return userMapper.toDto(user);
  }

  @Transactional
  @Override
  public UserDto activate(
          @NotNull UUID userId,
          @NotNull UUID changerUserId
  ) {
    superadminOrTheSameUserRequire(userId, changerUserId);

    User user = getUser(userId);

    user.activate();
    userRepository.save(user);

    user.getEvents().forEach(domainEventPublisher::publish);
    user.clearEvents();

    log.debug("UserService activate completed, userId={}", userId);
    return userMapper.toDto(user);
  }

  @Transactional
  @Override
  public UserDto deactivate(
          @NotNull UUID userId,
          @NotNull UUID changerUserId
  ) {
    superadminOrTheSameUserRequire(userId, changerUserId);

    User user = getUser(userId);

    user.deactivate();
    userRepository.save(user);
    user.getEvents().forEach(domainEventPublisher::publish);
    user.clearEvents();

    log.debug("UserService deactivate completed, userId={}", userId);
    return userMapper.toDto(user);
  }

  @Transactional
  @Override
  public UserDto delete(
          @NotNull UUID userId,
          @NotNull UUID changerUserId
  ) {
    superadminOrTheSameUserRequire(userId, changerUserId);

    if (workspaceMemberRepository.existsByUserIdAndRole(userId, WorkspaceRole.ADMIN)) {
      throw new EntityInUseException("Cannot delete user with id " + userId
              + " because this user is admin in workspace");
    }
    User user = getUser(userId);

    userRepository.delete(user);
    log.debug("UserService delete operation completed, userId={}", userId);
    return userMapper.toDto(user);
  }

  @Transactional(readOnly = true)
  @Override
  public UserDto getById(
          @NotNull UUID userId
  ) {
    User user = getUser(userId);

    log.debug("UserService getById operation completed, userId={}", userId);
    return userMapper.toDto(user);
  }

  @Transactional(readOnly = true)
  @Override
  public UserDto getByEmail(
          @NotBlank String email
  ) {
    User user = userRepository
            .findByEmail(email)
            .orElseThrow(() -> {
              log.error("user not found, email={}", email);
              return new NotFoundException("User with email " + email + " not found");
            });

    log.debug("UserService getByEmail operation completed, email={}", email);
    return userMapper.toDto(user);
  }

  // ================== helpers ======================

  private void superadminOrTheSameUserRequire(UUID userId, UUID changerId) {
    User changer = userRepository
            .findById(changerId)
            .orElseThrow(() -> new NotFoundException("User not found, id=" + changerId));

    if (!userId.equals(changerId) && !changer.getRole().equals(PlatformRole.SUPERADMIN)) {
      throw new AccessDeniedException("Access denied");
    }
  }

  private User getUser(UUID userId) {
    return userRepository
            .findById(userId)
            .orElseThrow(() -> {
              log.error("user not found, userId={}", userId);
              return new NotFoundException("User with userId " + userId + " not found");
            });
  }
}
