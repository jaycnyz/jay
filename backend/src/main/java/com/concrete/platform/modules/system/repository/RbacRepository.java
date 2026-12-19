package com.concrete.platform.modules.system.repository;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 用户-角色-权限关联表的读写（使用 JdbcTemplate 保持关联操作直观可控）。
 */
@Repository
public class RbacRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public RbacRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record RoleRow(Long id, String code, String name, String dataScope) {
    }

    public record UserRoleRow(Long userId, Long roleId, String roleCode, String roleName) {
    }

    public List<RoleRow> findRolesByUserId(Long userId) {
        String sql = """
                SELECT r.id, r.code, r.name, r.data_scope
                FROM sys_role r
                JOIN sys_user_role ur ON ur.role_id = r.id
                WHERE ur.user_id = :userId AND r.status = 'ENABLED'
                ORDER BY r.id
                """;
        return jdbc.query(sql, Map.of("userId", userId),
                (rs, rowNum) -> new RoleRow(rs.getLong("id"), rs.getString("code"),
                        rs.getString("name"), rs.getString("data_scope")));
    }

    public List<UserRoleRow> findRolesByUserIds(Collection<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return List.of();
        }
        String sql = """
                SELECT ur.user_id, r.id AS role_id, r.code, r.name
                FROM sys_user_role ur
                JOIN sys_role r ON r.id = ur.role_id
                WHERE ur.user_id IN (:userIds)
                ORDER BY r.id
                """;
        return jdbc.query(sql, new MapSqlParameterSource("userIds", userIds),
                (rs, rowNum) -> new UserRoleRow(rs.getLong("user_id"), rs.getLong("role_id"),
                        rs.getString("code"), rs.getString("name")));
    }

    public List<Long> findRoleIdsByUserId(Long userId) {
        return jdbc.queryForList(
                "SELECT role_id FROM sys_user_role WHERE user_id = :userId ORDER BY role_id",
                Map.of("userId", userId), Long.class);
    }

    public void replaceUserRoles(Long userId, Collection<Long> roleIds) {
        jdbc.update("DELETE FROM sys_user_role WHERE user_id = :userId", Map.of("userId", userId));
        if (roleIds == null || roleIds.isEmpty()) {
            return;
        }
        MapSqlParameterSource[] batch = roleIds.stream()
                .distinct()
                .map(roleId -> new MapSqlParameterSource()
                        .addValue("userId", userId)
                        .addValue("roleId", roleId))
                .toArray(MapSqlParameterSource[]::new);
        jdbc.batchUpdate("INSERT INTO sys_user_role (user_id, role_id) VALUES (:userId, :roleId)", batch);
    }

    public List<Long> findPermissionIdsByRoleId(Long roleId) {
        return jdbc.queryForList(
                "SELECT permission_id FROM sys_role_permission WHERE role_id = :roleId ORDER BY permission_id",
                Map.of("roleId", roleId), Long.class);
    }

    public Map<Long, List<Long>> findPermissionIdsByRoleIds(Collection<Long> roleIds) {
        if (roleIds == null || roleIds.isEmpty()) {
            return Map.of();
        }
        String sql = "SELECT role_id, permission_id FROM sys_role_permission WHERE role_id IN (:roleIds) ORDER BY permission_id";
        Map<Long, List<Long>> result = new HashMap<>();
        jdbc.query(sql, new MapSqlParameterSource("roleIds", roleIds), rs -> {
            result.computeIfAbsent(rs.getLong("role_id"), k -> new java.util.ArrayList<>())
                    .add(rs.getLong("permission_id"));
        });
        return result;
    }

    public void replaceRolePermissions(Long roleId, Collection<Long> permissionIds) {
        jdbc.update("DELETE FROM sys_role_permission WHERE role_id = :roleId", Map.of("roleId", roleId));
        if (permissionIds == null || permissionIds.isEmpty()) {
            return;
        }
        MapSqlParameterSource[] batch = permissionIds.stream()
                .distinct()
                .map(permissionId -> new MapSqlParameterSource()
                        .addValue("roleId", roleId)
                        .addValue("permissionId", permissionId))
                .toArray(MapSqlParameterSource[]::new);
        jdbc.batchUpdate("INSERT INTO sys_role_permission (role_id, permission_id) VALUES (:roleId, :permissionId)", batch);
    }

    public List<String> findPermissionCodesByUserId(Long userId) {
        String sql = """
                SELECT DISTINCT p.code
                FROM sys_permission p
                JOIN sys_role_permission rp ON rp.permission_id = p.id
                JOIN sys_user_role ur ON ur.role_id = rp.role_id
                JOIN sys_role r ON r.id = ur.role_id
                WHERE ur.user_id = :userId
                  AND p.status = 'ENABLED'
                  AND r.status = 'ENABLED'
                ORDER BY p.code
                """;
        return jdbc.queryForList(sql, Map.of("userId", userId), String.class);
    }

    /**
     * 查询角色关联的权限编码（用于角色授予/编辑时的权限边界校验）。
     */
    public Map<Long, Set<String>> findPermissionCodesByRoleIds(Collection<Long> roleIds) {
        if (roleIds == null || roleIds.isEmpty()) {
            return Map.of();
        }
        String sql = """
                SELECT rp.role_id, p.code
                FROM sys_role_permission rp
                JOIN sys_permission p ON p.id = rp.permission_id
                WHERE rp.role_id IN (:roleIds)
                ORDER BY p.code
                """;
        Map<Long, Set<String>> result = new HashMap<>();
        jdbc.query(sql, new MapSqlParameterSource("roleIds", roleIds), rs -> {
            result.computeIfAbsent(rs.getLong("role_id"), k -> new HashSet<>())
                    .add(rs.getString("code"));
        });
        return result;
    }

    public long countUsersByRoleId(Long roleId) {
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_user_role WHERE role_id = :roleId",
                Map.of("roleId", roleId), Long.class);
        return count == null ? 0L : count;
    }
}
