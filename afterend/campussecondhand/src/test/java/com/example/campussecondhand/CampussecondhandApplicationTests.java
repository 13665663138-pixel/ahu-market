package com.example.campussecondhand;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
        "app.orders.expiration-enabled=false",
        "jwt.secret=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA==",
        "spring.datasource.url=jdbc:h2:mem:boot_context;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.mail.username=test@example.invalid",
        "spring.mail.password=test-only",
        "spring.sql.init.mode=never"
})
class CampussecondhandApplicationTests {

    @Test
    void contextLoads() {
    }

}
