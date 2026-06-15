package com.assignment.dao;

import com.assignment.model.User;
import com.assignment.config.DBConnection;
import java.sql.*;

public class UserDAO {

    public User login(String email, String password) {
        String sql = "SELECT * FROM users WHERE email = ? AND password = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, email);
            ps.setString(2, password);
            ResultSet rs = ps.executeQuery();
            if (rs.next()) {
                User user = new User();
                user.setId(rs.getInt("id"));
                user.setFullName(rs.getString("full_name"));
                user.setEmail(rs.getString("email"));
                user.setRole(rs.getString("role"));
                return user;
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return null;
    }

    public boolean register(User user) throws RuntimeException {
        String checkSql = "SELECT id FROM users WHERE email = ?";
        String insertSql = "INSERT INTO users (full_name, email, password, role) VALUES (?, ?, ?, 'student')";
        try (Connection conn = DBConnection.getConnection()) {
            PreparedStatement check = conn.prepareStatement(checkSql);
            check.setString(1, user.getEmail());
            ResultSet checkRs = check.executeQuery();
            if (checkRs.next()) {
                return false; // genuinely a duplicate
            }

            PreparedStatement ps = conn.prepareStatement(insertSql, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, user.getFullName());
            ps.setString(2, user.getEmail());
            ps.setString(3, user.getPassword());
            int rows = ps.executeUpdate();
            if (rows > 0) {
                ResultSet keys = ps.getGeneratedKeys();
                if (keys.next()) {
                    int newStudentId = keys.getInt(1);
                    assignAllAssignmentsToStudent(conn, newStudentId);
                }
                return true;
            }
        } catch (SQLException e) {
            // THROW instead of swallowing — exposes the real root cause
            throw new RuntimeException("DB ERROR in register(): " + e.getMessage(), e);
        }
        return false;
    }

    private void assignAllAssignmentsToStudent(Connection conn, int studentId) throws SQLException {
        String getAssignments = "SELECT id FROM assignments";
        String insertSA = "INSERT IGNORE INTO student_assignments (student_id, assignment_id, status) VALUES (?, ?, 'Pending')";
        try (PreparedStatement ps1 = conn.prepareStatement(getAssignments);
             PreparedStatement ps2 = conn.prepareStatement(insertSA)) {
            ResultSet rs = ps1.executeQuery();
            while (rs.next()) {
                ps2.setInt(1, studentId);
                ps2.setInt(2, rs.getInt("id"));
                ps2.addBatch();
            }
            ps2.executeBatch();
        }
    }

    public int getTotalStudents() {
        String sql = "SELECT COUNT(*) FROM users WHERE role = 'student'";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) return rs.getInt(1);
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return 0;
    }
}