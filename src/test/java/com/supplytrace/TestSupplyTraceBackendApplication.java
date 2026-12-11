package com.supplytrace;

import org.springframework.boot.SpringApplication;

public class TestSupplyTraceBackendApplication {

	public static void main(String[] args) {
		SpringApplication.from(SupplyTraceBackendApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
