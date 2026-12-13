package com.paylink.paylink;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:paylink;DB_CLOSE_DELAY=-1")
class PaylinkApplicationTests {

	@Test
	void contextLoads() {
	}

}
