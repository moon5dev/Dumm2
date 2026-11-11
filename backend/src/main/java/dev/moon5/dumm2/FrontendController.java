package dev.moon5.dumm2;

import org.springframework.boot.autoconfigure.condition.ConditionalOnResource;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
@ConditionalOnResource(resources = "classpath:/static/index.html")
class FrontendController {
    @GetMapping({"/board/**", "/mes/**", "/erp/**"})
    String index() {
        return "forward:/index.html";
    }
}
