package tn.issat.medical.sample_service;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HelloController {
    @GetMapping("/hello")
    public String starter(){
        return "hello from sample service";
    }
}
