package tn.issat.medical.rendez_vous_service.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tn.issat.medical.rendez_vous_service.exception.CalendrierUnavailableException;
import tn.issat.medical.rendez_vous_service.exception.SlotNotFoundException;
import tn.issat.medical.rendez_vous_service.exception.SlotUnavailableException;

import java.util.UUID;

@Component
public class CalendrierClient {

    private static final String HEADER_NAME = "X-Internal-Key";

    private final RestClient restClient;
    private final String internalApiKey;

    public CalendrierClient(
            RestClient calendrierRestClient,
            @Value("${internal.api-key}") String internalApiKey
    ) {
        this.restClient = calendrierRestClient;
        this.internalApiKey = internalApiKey;
    }

    public SlotSnapshot reserve(UUID slotId) {
        try {
            return restClient.post()
                    .uri("/internal/slots/{id}/reserve", slotId)
                    .header(HEADER_NAME, internalApiKey)
                    .retrieve()
                    .body(SlotSnapshot.class);
        } catch (HttpClientErrorException ex) {
            if (ex.getStatusCode() == HttpStatus.CONFLICT) {
                throw new SlotUnavailableException("Slot is already booked or unavailable: " + slotId);
            }
            if (ex.getStatusCode() == HttpStatus.NOT_FOUND) {
                throw new SlotNotFoundException("Slot not found: " + slotId);
            }
            throw new CalendrierUnavailableException("Unexpected client error from calendrier-service", ex);
        } catch (RestClientException ex) {
            throw new CalendrierUnavailableException("calendrier-service is unavailable", ex);
        }
    }

    public void release(UUID slotId) {
        try {
            restClient.post()
                    .uri("/internal/slots/{id}/release", slotId)
                    .header(HEADER_NAME, internalApiKey)
                    .retrieve()
                    .toBodilessEntity();
        } catch (HttpClientErrorException ex) {
            if (ex.getStatusCode() == HttpStatus.NOT_FOUND) {
                throw new SlotNotFoundException("Slot not found during release: " + slotId);
            }
            throw new CalendrierUnavailableException("Unexpected client error releasing slot in calendrier-service", ex);
        } catch (RestClientException ex) {
            throw new CalendrierUnavailableException("calendrier-service is unavailable during release", ex);
        }
    }
}
