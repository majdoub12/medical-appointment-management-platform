package tn.issat.medical.discovery_server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.netflix.eureka.server.EnableEurekaServer;

@SpringBootApplication
@EnableEurekaServer
public class DiscoveryServierApplication {

	public static void main(String[] args) {
		SpringApplication.run(DiscoveryServierApplication.class, args);
	}

}
