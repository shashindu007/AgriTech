package lk.agritech.connect;

import org.springframework.boot.SpringApplication;

public class TestAgritechConnectApplication {

	public static void main(String[] args) {
		SpringApplication.from(AgritechConnectApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
