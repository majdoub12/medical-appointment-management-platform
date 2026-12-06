package tn.issat.medical.rendez_vous_service.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

@Configuration
public class ClinicConfig {

    @Bean
    public ZoneId clinicZone(@Value("${clinic.zone-id}") String zoneId) {
        return ZoneId.of(zoneId);
    }

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
