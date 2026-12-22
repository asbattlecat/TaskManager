package org.example.taskmanager.taskmanager.domain.enums;

import org.jspecify.annotations.Nullable;
import org.springframework.security.core.GrantedAuthority;

public enum PlatformRole implements GrantedAuthority {
  USER,
  SUPERADMIN;

  @Override
  public @Nullable String getAuthority() {
    return "ROLE_" + name();
  }

}
