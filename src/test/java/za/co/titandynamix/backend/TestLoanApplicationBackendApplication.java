package za.co.titandynamix.backend;

import org.springframework.boot.SpringApplication;

public class TestLoanApplicationBackendApplication {

	public static void main(String[] args) {
		SpringApplication.from(LoanApplicationBackendApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
