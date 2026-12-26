package com.example.demo;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

// Boots against the Compose stack's MariaDB, which `docker-compose.e2e.yml`
// publishes on `localhost:3307` with `music`/`music` credentials - the same
// defaults `E2ESupport` uses, so `./mvnw test` needs no datasource env vars
// whenever the stack is running.
@SpringBootTest(
  properties = {
    "spring.datasource.url=jdbc:mariadb://localhost:3307/music",
    "spring.datasource.username=music",
    "spring.datasource.password=music",
  }
)
class DemoApplicationTests {

  @Test
  void contextLoads() {}
}
