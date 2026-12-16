package com.supplytrace.shared;

import com.supplytrace.shared.exception.*;
import com.supplytrace.shared.web.CorrelationIdFilter;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.*;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class HttpFoundationTests {
    @RestController static class ExampleController {
        @GetMapping("/conflict") Object conflict(){throw new ConflictException("Email is already registered.");}
        @GetMapping("/missing") Object missing(){throw new ResourceNotFoundException("Company was not found.");}
        @GetMapping("/rule") Object rule(){throw new BusinessRuleException("Owner cannot leave.");}
    }
    @Test void domainErrorsBecomeProblemDetails() throws Exception {
        var mvc=MockMvcBuilders.standaloneSetup(new ExampleController()).setControllerAdvice(new ApiExceptionHandler()).build();
        for(var entry:java.util.Map.of("/conflict",409,"/missing",404,"/rule",422).entrySet()) {
            mvc.perform(get(entry.getKey())).andExpect(status().is(entry.getValue()))
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.status").value(entry.getValue()));
        }
    }
    @Test void correlationIdIsAvailableInsideRequestAndRemovedAfterward() throws Exception {
        var req=new MockHttpServletRequest(); var res=new MockHttpServletResponse();
        req.addHeader("X-Correlation-Id","request-123");
        new CorrelationIdFilter().doFilter(req,res,(a,b)->assertThat(MDC.get("correlationId")).isEqualTo("request-123"));
        assertThat(res.getHeader("X-Correlation-Id")).isEqualTo("request-123");
        assertThat(MDC.get("correlationId")).isNull();
    }
    @Test void unsafeCorrelationIdIsReplacedAndContextRestoredEvenOnFailure() {
        var req=new MockHttpServletRequest(); var res=new MockHttpServletResponse();
        req.addHeader("X-Correlation-Id","bad id with spaces"); MDC.put("correlationId","outer");
        try {
            assertThatThrownBy(()->new CorrelationIdFilter().doFilter(req,res,(a,b)->{throw new jakarta.servlet.ServletException("test");}))
                .isInstanceOf(jakarta.servlet.ServletException.class);
            assertThat(res.getHeader("X-Correlation-Id")).matches("[0-9a-f-]{36}");
            assertThat(MDC.get("correlationId")).isEqualTo("outer");
        } finally {MDC.clear();}
    }
}
