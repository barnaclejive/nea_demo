package com.neademo.api;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.mysql.MySQLContainer;

/**
 * Base class for tests that need the application running against a real MySQL.
 * One throwaway container (needs Docker) is started for the whole test run and
 * shared, and the tables are created from the entity classes as in the real app.
 */
@SpringBootTest(properties = "app.security.api-clients.test-client=test-key")
public abstract class MySqlTest {

    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4");

    static {
        MYSQL.start();
    }
}
