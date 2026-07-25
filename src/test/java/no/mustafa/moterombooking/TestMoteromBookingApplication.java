package no.mustafa.moterombooking;

import org.springframework.boot.SpringApplication;

public class TestMoteromBookingApplication {

	public static void main(String[] args) {
		SpringApplication.from(MoteromBookingApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
