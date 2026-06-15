package com.assignment.dao;

import com.assignment.model.Assignment;
import com.assignment.config.DBConnection;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class AssignmentDAO {

    // ─── ADMIN METHODS ───────────────────────────────────────────────
    public List<Assignment> getAllAssignments() {
        List<Assignment> list = new ArrayList<>();
        String sql = "SELECT * FROM assignments ORDER BY due_date ASC";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(mapAssignment(rs));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return list;
    }

    public Assignment getAssignmentById(int id) {
        String sql = "SELECT * FROM assignments WHERE id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            ResultSet rs = ps.executeQuery();
            if (rs.next()) return mapAssignment(rs);
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return null;
    }

    public boolean addAssignment(Assignment a) {
        String sql = "INSERT INTO assignments (title, subject, description, due_date, priority, created_by) VALUES (?, ?, ?, ?, ?, ?)";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, a.getTitle());
            ps.setString(2, a.getSubject());
            ps.setString(3, a.getDescription());
            ps.setDate(4, a.getDueDate());
            ps.setString(5, a.getPriority());
            ps.setInt(6, a.getCreatedBy());
            int rows = ps.executeUpdate();
            if (rows > 0) {
                ResultSet keys = ps.getGeneratedKeys();
                if (keys.next()) {
                    int newId = keys.getInt(1);
                    assignToAllStudents(conn, newId);
                }
                return true;
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return false;
    }

    private void assignToAllStudents(Connection conn, int assignmentId) throws SQLException {
        String getStudents = "SELECT id FROM users WHERE role = 'student'";
        String insertSA = "INSERT IGNORE INTO student_assignments (student_id, assignment_id, status) VALUES (?, ?, 'Pending')";
        try (PreparedStatement ps1 = conn.prepareStatement(getStudents);
             PreparedStatement ps2 = conn.prepareStatement(insertSA)) {
            ResultSet rs = ps1.executeQuery();
            while (rs.next()) {
                ps2.setInt(1, rs.getInt("id"));
                ps2.setInt(2, assignmentId);
                ps2.addBatch();
            }
            ps2.executeBatch();
        }
    }

    public boolean updateAssignment(Assignment a) {
        String sql = "UPDATE assignments SET title=?, subject=?, description=?, due_date=?, priority=? WHERE id=?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, a.getTitle());
            ps.setString(2, a.getSubject());
            ps.setString(3, a.getDescription());
            ps.setDate(4, a.getDueDate());
            ps.setString(5, a.getPriority());
            ps.setInt(6, a.getId());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return false;
    }

    public boolean deleteAssignment(int id) {
        String sql = "DELETE FROM assignments WHERE id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return false;
    }

    // ─── STUDENT METHODS ──────────────────────────────────────────────
    public List<Assignment> getAssignmentsForStudent(int studentId) {
        List<Assignment> list = new ArrayList<>();
        String sql = "SELECT a.*, sa.status, sa.id as sa_id FROM assignments a " +
                "JOIN student_assignments sa ON a.id = sa.assignment_id " +
                "WHERE sa.student_id = ? ORDER BY a.due_date ASC";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, studentId);
            ResultSet rs = ps.executeQuery();
            while (rs.next()) {
                Assignment a = mapAssignment(rs);
                a.setStatus(rs.getString("status"));
                a.setSaId(rs.getInt("sa_id"));
                if (!"Completed".equals(a.getStatus()) && a.getDueDate().before(new java.util.Date())) {
                    a.setStatus("Overdue");
                }
                list.add(a);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return list;
    }

    public List<Assignment> searchAssignments(int studentId, String keyword) {
        List<Assignment> list = new ArrayList<>();
        String sql = "SELECT a.*, sa.status, sa.id as sa_id FROM assignments a " +
                "JOIN student_assignments sa ON a.id = sa.assignment_id " +
                "WHERE sa.student_id = ? AND (LOWER(a.title) LIKE ? OR LOWER(a.subject) LIKE ?) " +
                "ORDER BY a.due_date ASC";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, studentId);
            String kw = "%" + keyword.toLowerCase() + "%";
            ps.setString(2, kw);
            ps.setString(3, kw);
            ResultSet rs = ps.executeQuery();
            while (rs.next()) {
                Assignment a = mapAssignment(rs);
                a.setStatus(rs.getString("status"));
                a.setSaId(rs.getInt("sa_id"));
                if (!"Completed".equals(a.getStatus()) && a.getDueDate().before(new java.util.Date())) {
                    a.setStatus("Overdue");
                }
                list.add(a);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return list;
    }

    public boolean markAsCompleted(int studentId, int assignmentId) {
        String sql = "UPDATE student_assignments SET status='Completed', submitted_at=NOW() " +
                "WHERE student_id=? AND assignment_id=?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, studentId);
            ps.setInt(2, assignmentId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return false;
    }

    public boolean toggleStatus(int saId, int studentId, String currentStatus) {
        String targetStatus = "Completed".equals(currentStatus) ? "Pending" : "Completed";
        String sql = "UPDATE student_assignments SET status=?, submitted_at=? WHERE id=? AND student_id=?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, targetStatus);
            if ("Completed".equals(targetStatus)) {
                ps.setTimestamp(2, new Timestamp(System.currentTimeMillis()));
            } else {
                ps.setNull(2, Types.TIMESTAMP);
            }
            ps.setInt(3, saId);
            ps.setInt(4, studentId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return false;
    }

    // ─── STATISTICS ───────────────────────────────────────────────────
    public int getTotalAssignments() {
        return countQuery("SELECT COUNT(*) FROM assignments");
    }

    public int getStudentPendingCount(int studentId) {
        return countWithParam("SELECT COUNT(*) FROM student_assignments WHERE student_id=? AND status='Pending'", studentId);
    }

    public int getStudentCompletedCount(int studentId) {
        return countWithParam("SELECT COUNT(*) FROM student_assignments WHERE student_id=? AND status='Completed'", studentId);
    }

    public int getStudentOverdueCount(int studentId) {
        return countWithParam("SELECT COUNT(*) FROM student_assignments WHERE student_id=? AND status='Overdue'", studentId);
    }

    public int getAdminPendingCount() {
        return countQuery("SELECT COUNT(*) FROM student_assignments WHERE status='Pending'");
    }

    public int getAdminCompletedCount() {
        return countQuery("SELECT COUNT(*) FROM student_assignments WHERE status='Completed'");
    }

    public int getAdminOverdueCount() {
        return countQuery("SELECT COUNT(*) FROM student_assignments WHERE status='Overdue'");
    }

    private int countWithParam(String sql, int param) {
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, param);
            ResultSet rs = ps.executeQuery();
            if (rs.next()) return rs.getInt(1);
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return 0;
    }

    private int countQuery(String sql) {
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) return rs.getInt(1);
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return 0;
    }

    private Assignment mapAssignment(ResultSet rs) throws SQLException {
        Assignment a = new Assignment();
        a.setId(rs.getInt("id"));
        a.setTitle(rs.getString("title"));
        a.setSubject(rs.getString("subject"));
        a.setDescription(rs.getString("description"));
        a.setDueDate(rs.getDate("due_date"));
        a.setPriority(rs.getString("priority"));
        a.setCreatedBy(rs.getInt("created_by"));
        a.setCreatedAt(rs.getTimestamp("created_at"));
        return a;
    }
}