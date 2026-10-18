package lk.agritech.connect;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationContext;

@IntegrationTest
class AgritechConnectApplicationTests {

	@Test
	void contextLoads(ApplicationContext context) {
		assertThat(context.getBean(AgritechConnectApplication.class)).isNotNull();
	}

}
