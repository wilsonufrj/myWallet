package br.project.mywallet;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;

@SpringBootApplication
@ComponentScan(basePackages = "br.project.mywallet") // Ensure mappers are discovered
public class MyWalletApplication {
    
	public static void main(String[] args) {
		SpringApplication.run(MyWalletApplication.class, args);                
	}

}
