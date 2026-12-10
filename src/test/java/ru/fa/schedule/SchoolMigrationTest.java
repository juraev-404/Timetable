package ru.fa.schedule;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import java.sql.*;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;

class SchoolMigrationTest {
    @Test void upgradesExistingSingleSchoolDatabaseAndRejectsCrossSchoolForeignKeys() throws Exception {
        String url = "jdbc:h2:mem:migration-" + UUID.randomUUID() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1";
        Flyway.configure().dataSource(url,"sa","").target("1").load().migrate();
        try (Connection db = DriverManager.getConnection(url,"sa",""); Statement sql = db.createStatement()) {
            sql.executeUpdate("INSERT INTO directory_entry (id,kind,name) VALUES (1,'CLASS','7А'),(2,'SUBJECT','Математика'),(3,'TEACHER','Учитель'),(4,'ROOM','201')");
            sql.executeUpdate("INSERT INTO app_user (username,password_hash,full_name,role,school_class_id) VALUES ('legacy','original-hash','Ученик','STUDENT',1)");
            sql.executeUpdate("INSERT INTO lesson (lesson_date,start_time,end_time,school_class_id,subject_id,teacher_id,room_id,status,note) VALUES ('2026-12-07','09:00','09:45',1,2,3,4,'PLANNED','Исходный урок')");
        }
        Flyway.configure().dataSource(url,"sa","").load().migrate();
        try (Connection db = DriverManager.getConnection(url,"sa",""); Statement sql = db.createStatement()) {
            try (ResultSet user = sql.executeQuery("SELECT school_id,approval_status,password_hash,school_class_id FROM app_user WHERE username='legacy'")) {
                assertThat(user.next()).isTrue(); assertThat(user.getLong(1)).isEqualTo(1);
                assertThat(user.getString(2)).isEqualTo("APPROVED"); assertThat(user.getString(3)).isEqualTo("original-hash");
                assertThat(user.getLong(4)).isEqualTo(1);
            }
            try (ResultSet lesson = sql.executeQuery("SELECT school_id,note FROM lesson")) {
                assertThat(lesson.next()).isTrue(); assertThat(lesson.getLong(1)).isEqualTo(1);
                assertThat(lesson.getString(2)).isEqualTo("Исходный урок");
            }
            sql.executeUpdate("INSERT INTO school (name) VALUES ('Вторая школа')");
            sql.executeUpdate("INSERT INTO directory_entry (id,school_id,kind,name) VALUES (5,2,'CLASS','7А')");
            assertThatThrownBy(() -> sql.executeUpdate("UPDATE lesson SET school_class_id=5")).isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> sql.executeUpdate("UPDATE app_user SET school_class_id=5")).isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> sql.executeUpdate("INSERT INTO app_user (username,password_hash,full_name,role,school_id,approval_status) VALUES ('unscoped','hash','ФИО','STUDENT',NULL,'APPROVED')")).isInstanceOf(SQLException.class);
        }
    }
}
