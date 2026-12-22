package com.cassin.user.admin;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.cassin.auth.AuthUser;
import com.cassin.common.dto.PageResponse;
import com.cassin.user.Role;
import com.cassin.user.UserStatus;
import com.cassin.user.admin.dto.AdminUserDetail;
import com.cassin.user.admin.dto.AdminUserOverview;
import com.cassin.user.admin.dto.AdminUserSummary;
import com.cassin.user.admin.dto.ChangeRoleRequest;
import com.cassin.user.admin.dto.LockUserRequest;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** [THÊM] Quản lý người dùng. /api/admin/** đã giới hạn ROLE_ADMIN ở SecurityConfig. */
@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
public class AdminUserController {
  private final AdminUserService service;

  /** GET /api/admin/users?q=&role=&status=&provider=&sort=lastLoginAt,desc&page=0&size=20 */
  @GetMapping
  public PageResponse<AdminUserSummary> list(@RequestParam(required = false) String q,
      @RequestParam(required = false) Role role, @RequestParam(required = false) UserStatus status,
      @RequestParam(required = false) SignInProvider provider, @RequestParam(required = false) String sort,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
    return service.list(q, role, status, provider, sort, page, size);
  }

  @GetMapping("/overview")
  public AdminUserOverview overview() {
    return service.overview();
  }

  @GetMapping("/{id}")
  public AdminUserDetail detail(@PathVariable Long id, @AuthenticationPrincipal AuthUser admin) {
    return service.detail(id, admin.id());
  }

  @PatchMapping("/{id}/lock")
  public AdminUserDetail lock(@PathVariable Long id, @Valid @RequestBody LockUserRequest request,
      @AuthenticationPrincipal AuthUser admin) {
    return service.lock(id, request.reason(), admin.id());
  }

  @PatchMapping("/{id}/unlock")
  public AdminUserDetail unlock(@PathVariable Long id, @AuthenticationPrincipal AuthUser admin) {
    return service.unlock(id, admin.id());
  }

  @PostMapping("/{id}/logout-all")
  public AdminUserDetail logoutAll(@PathVariable Long id, @AuthenticationPrincipal AuthUser admin) {
    return service.logoutAll(id, admin.id());
  }

  @PatchMapping("/{id}/role")
  public AdminUserDetail changeRole(@PathVariable Long id, @Valid @RequestBody ChangeRoleRequest request,
      @AuthenticationPrincipal AuthUser admin) {
    return service.changeRole(id, request.role(), admin.id());
  }

  /** DELETE /api/admin/users/{id}?confirmEmail=... (gõ lại email để tránh xóa nhầm) */
  @DeleteMapping("/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void delete(@PathVariable Long id, @RequestParam String confirmEmail,
      @AuthenticationPrincipal AuthUser admin) {
    service.delete(id, confirmEmail, admin.id());
  }
}
