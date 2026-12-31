/*
 * SPDX-FileCopyrightText: Copyright (c) 2012-2026 Yegor Bugayenko
 * SPDX-License-Identifier: MIT
 */
package com.jcabi.jdbc;

import com.mysql.cj.jdbc.MysqlDataSource;
import java.sql.CallableStatement;
import java.sql.Types;
import javax.sql.DataSource;
import org.apache.commons.lang3.StringUtils;
import org.hamcrest.MatcherAssert;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.JdbcDatabaseContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/**
 * Integration case for {@link JdbcSession} on MySQL.
 *
 * @since 0.17.6
 */
@Testcontainers(disabledWithoutDocker = true)
final class JdbcSessionMySqlITCase {

    /**
     * The database container.
     */
    @Container
    private final JdbcDatabaseContainer<?> container =
        new MySQLContainer("mysql:8.0.46");

    @Test
    void runsExpectedMysqlVersion() throws Exception {
        MatcherAssert.assertThat(
            "MySQL server version does not match the pinned image",
            new JdbcSession(this.source())
                .sql("SELECT VERSION()")
                .select(new SingleOutcome<>(String.class)),
            Matchers.is("8.0.46")
        );
    }

    @Test
    void worksWithExecute() throws Exception {
        new JdbcSession(this.source())
            .autocommit(false)
            .sql("CREATE TABLE foo (name VARCHAR(50))")
            .execute()
            .sql("INSERT INTO foo (name) VALUES (?)")
            .set("Jeff Lebowski")
            .execute()
            .commit();
        MatcherAssert.assertThat("should complete", true, Matchers.is(true));
    }

    @Test
    @SuppressWarnings("PMD.UnnecessaryLocalRule")
    void worksLastInsertId() throws Exception {
        final String create = StringUtils.join(
            "CREATE TABLE IF NOT EXISTS foo (",
            "id INT NOT NULL AUTO_INCREMENT, ",
            "name VARCHAR(50), ",
            "PRIMARY KEY (id)",
            ")"
        );
        new JdbcSession(this.source())
            .sql(create)
            .execute();
        MatcherAssert.assertThat(
            "result should be equal 1",
            new JdbcSession(this.source())
                .sql("INSERT INTO foo (name) VALUES (?)")
                .set("test")
                .insert(Outcome.LAST_INSERT_ID),
            Matchers.is(1L)
        );
    }

    @Test
    @SuppressWarnings("PMD.UnnecessaryLocalRule")
    void worksLastInsertIdAndTransaction() throws Exception {
        final String create = StringUtils.join(
            "CREATE TABLE IF NOT EXISTS foo (",
            "id INT NOT NULL AUTO_INCREMENT, ",
            "name VARCHAR(50), ",
            "PRIMARY KEY (id)",
            ")"
        );
        new JdbcSession(this.source())
            .sql(create)
            .execute();
        final JdbcSession session = new JdbcSession(this.source());
        MatcherAssert.assertThat(
            "result should be equal 1",
            session
                .autocommit(false)
                .sql("START TRANSACTION")
                .execute()
                .sql("INSERT INTO foo (name) VALUES (?)")
                .set("test")
                .insert(Outcome.LAST_INSERT_ID),
            Matchers.is(1L)
        );
        session.rollback();
    }

    @Test
    @SuppressWarnings("PMD.UnnecessaryLocalRule")
    void callsFunctionWithOutParam() throws Exception {
        final String proc = StringUtils.join(
            "CREATE PROCEDURE proc(OUT username text, OUT day date) ",
            "BEGIN SELECT name, CURDATE() INTO username, day ",
            "FROM users; ",
            "SELECT username, day; ",
            "END"
        );
        new JdbcSession(this.source())
            .autocommit(false)
            .sql("CREATE TABLE IF NOT EXISTS users (name VARCHAR(50))")
            .execute()
            .sql("INSERT INTO users (name) VALUES (?)")
            .set("Jeff Charles").execute()
            .sql(proc).execute().commit();
        final Preparation prep = stmt -> {
            ((CallableStatement) stmt).registerOutParameter(1, Types.VARCHAR);
            ((CallableStatement) stmt).registerOutParameter(2, Types.DATE);
        };
        final Object[] result = new JdbcSession(this.source())
            .sql("CALL proc(?, ?)")
            .prepare(prep)
            .call(new StoredProcedureOutcome<>(1, 2));
        MatcherAssert.assertThat(
            "first item of result array should contains user name Jeff Charles and not null date",
            result,
            Matchers.arrayContaining(
                Matchers.is("Jeff Charles"),
                Matchers.notNullValue()
            )
        );
    }

    private DataSource source() {
        final MysqlDataSource src = new MysqlDataSource();
        src.setUrl(this.container.getJdbcUrl());
        src.setUser(this.container.getUsername());
        src.setPassword(this.container.getPassword());
        return src;
    }
}
