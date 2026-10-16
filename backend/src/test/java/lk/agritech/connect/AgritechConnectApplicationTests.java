package lk.agritech.connect;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class AgritechConnectApplicationTests {

	@Test
	void contextLoads(ApplicationContext context) {
		assertThat(context.getBean(AgritechConnectApplication.class)).isNotNull();
	}

}
