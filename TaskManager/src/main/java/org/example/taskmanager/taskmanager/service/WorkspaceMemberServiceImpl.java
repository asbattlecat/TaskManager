package org.example.taskmanager.taskmanager.service;

import jakarta.validation.constraints.NotNull;
import lombok.extern.slf4j.Slf4j;
import org.example.taskmanager.taskmanager.controller.dto.response.WorkspaceMemberDto;
import org.example.taskmanager.taskmanager.domain.aggregate.WorkspaceMember;
import org.example.taskmanager.taskmanager.domain.enums.WorkspaceMemberState;
import org.example.taskmanager.taskmanager.domain.enums.WorkspaceRole;
import org.example.taskmanager.taskmanager.domain.port.UserAccessPort;
import org.example.taskmanager.taskmanager.domain.port.WorkspaceAccessPort;
import org.example.taskmanager.taskmanager.infrastructure.exception.AlreadyExistsException;
import org.example.taskmanager.taskmanager.infrastructure.exception.EntityInUseException;
import org.example.taskmanager.taskmanager.infrastructure.exception.NotFoundException;
import org.example.taskmanager.taskmanager.mapper.WorkspaceMemberMapper;
import org.example.taskmanager.taskmanager.repository.UserRepository;
import org.example.taskmanager.taskmanager.repository.WorkspaceMemberRepository;
import org.example.taskmanager.taskmanager.repository.WorkspaceRepository;
import org.example.taskmanager.taskmanager.service.interfaces.WorkspaceMemberService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@Validated
public class WorkspaceMemberServiceImpl implements WorkspaceMemberService {
  private final WorkspaceMemberRepository workspaceMemberRepository;
  private final WorkspaceMemberMapper workspaceMemberMapper;
  private final WorkspaceAccessPort workspaceAccessPort;
  private final UserAccessPort userAccessPort;

  public WorkspaceMemberServiceImpl(
          WorkspaceMemberRepository workspaceMemberRepository,
          WorkspaceMemberMapper workspaceMemberMapper,
          WorkspaceAccessPort workspaceAccessPort,
          UserAccessPort userAccessPort
  ) {
    this.workspaceMemberRepository = workspaceMemberRepository;
    this.workspaceMemberMapper = workspaceMemberMapper;
    this.workspaceAccessPort = workspaceAccessPort;
    this.userAccessPort = userAccessPort;
  }

  @Transactional
  @Override
  public WorkspaceMemberDto create(
          @NotNull UUID workspaceId,
          @NotNull UUID userId,
          @NotNull WorkspaceRole role
  ) {
    log.info("Creating workspace member, workspaceId={}, userId={}, role={}", workspaceId, userId, role);
    checkUserExists(userId);
    checkWorkspaceExists(workspaceId);

    if (workspaceMemberRepository.existsByUserIdAndWorkspaceId(userId, workspaceId)) {
      throw new AlreadyExistsException("WorkspaceMember with workspaceId " + workspaceId
              + " and userId " + userId + " already exists");
    }

    WorkspaceMember workspaceMember = new WorkspaceMember(workspaceId, userId, role);
    workspaceMemberRepository.save(workspaceMember);

    log.debug("Workspace member created and saved in database, workspaceMemberId={}", workspaceMember.getId());
    return workspaceMemberMapper.toDto(workspaceMember);
  }

  @Transactional
  @Override
  public WorkspaceMemberDto setRoleToMember(
          @NotNull UUID memberId,
          @NotNull WorkspaceRole role
  ) {
    WorkspaceMember workspaceMember = getMember(memberId);

    workspaceMember.changeRole(role);
    workspaceMemberRepository.save(workspaceMember);

    log.info("WorkspaceMemberService setRoleToMember completed, workspaceMemberId={}, role={}", memberId, role);
    return workspaceMemberMapper.toDto(workspaceMember);
  }

  // TODO: добавить пагинацию?
  @Transactional
  @Override
  public List<WorkspaceMemberDto> getMembersOfWorkspace(
          @NotNull UUID workspaceId
  ) {
    List<WorkspaceMember> members = workspaceMemberRepository.findAllByWorkspaceId(workspaceId);

    log.info("WorkspaceMemberService getMembersOfWorkspace  completed, workspaceId={}", workspaceId);
    return members.stream().map(workspaceMemberMapper::toDto).toList();
  }

  @Transactional
  @Override
  public WorkspaceMemberDto delete(
          @NotNull UUID workspaceMemberId
  ) {
    WorkspaceMember member = getMember(workspaceMemberId);

    if (member.getRole() == WorkspaceRole.OWNER) {
      throw new EntityInUseException("Cannot delete workspace member, he is owner of workspace. WorkspaceMemberId="
              + workspaceMemberId);
    }

    workspaceMemberRepository.delete(member);

    log.info("WorkspaceMemberService delete completed workspaceMemberId={}", workspaceMemberId);
    return workspaceMemberMapper.toDto(member);
  }

  @Transactional
  @Override
  public List<WorkspaceMemberDto> archiveByUser(
          @NotNull UUID userId
  ) {
    checkUserExists(userId);

    List<WorkspaceMember> members = workspaceMemberRepository.findAllByUserId(userId);
    for (WorkspaceMember member : members) {
      if (member.getState() != WorkspaceMemberState.ACTIVE) continue;

      member.archive();
      workspaceMemberRepository.save(member);
    }

    log.debug("WorkspaceMemberService archiveByUser completed, userId={}", userId);
    return members.stream().map(workspaceMemberMapper::toDto).toList();
  }

  @Transactional
  @Override
  public List<WorkspaceMemberDto> unarchiveByUser(
          @NotNull UUID userId
  ) {
    checkUserExists(userId);

    List<WorkspaceMember> members = workspaceMemberRepository.findAllByUserId(userId);
    for (WorkspaceMember member : members) {
      if (member.getState() != WorkspaceMemberState.USER_ARCHIVED) continue;

      member.unarchive();
      workspaceMemberRepository.save(member);
    }

    log.debug("WorkspaceMemberService unarchiveByUser completed, userId={}", userId);
    return members.stream().map(workspaceMemberMapper::toDto).toList();
  }

  @Transactional
  @Override
  public WorkspaceMemberDto blockByManager(
          @NotNull UUID workspaceMemberId
  ) {
    WorkspaceMember member = getMember(workspaceMemberId);

    member.block();
    workspaceMemberRepository.save(member);

    log.debug("WorkspaceMemberService blockByManager completed, workspaceMemberId={}", workspaceMemberId);
    return workspaceMemberMapper.toDto(member);
  }

  @Transactional
  @Override
  public WorkspaceMemberDto unblockByManager(
          @NotNull UUID workspaceMemberId
  ) {
    WorkspaceMember member = getMember(workspaceMemberId);

    member.unblock();
    workspaceMemberRepository.save(member);

    log.debug("WorkspaceMemberService unblockByManager completed, workspaceMemberId={}", workspaceMemberId);
    return workspaceMemberMapper.toDto(member);
  }

  // ================ helpers =================

  private void checkUserExists(UUID userId) {
    if (!userAccessPort.exists(userId)) {
      throw new NotFoundException("User with id " + userId + " not found");
    }
  }
  private void checkWorkspaceExists(UUID workspaceId) {
    if (!workspaceAccessPort.exists(workspaceId)) {
      throw new NotFoundException("Workspace with id " + workspaceId + " not found");
    }
  }

  private WorkspaceMember getMember(UUID workspaceMemberId) {
    return workspaceMemberRepository
            .findById(workspaceMemberId)
            .orElseThrow(() ->
                    new NotFoundException("Member with id " + workspaceMemberId));
  }
}
