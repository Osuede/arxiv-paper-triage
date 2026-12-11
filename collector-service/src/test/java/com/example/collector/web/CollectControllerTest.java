package com.example.collector.web;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.example.collector.application.CollectAccepted;
import com.example.collector.application.CollectService;
import com.example.collector.domain.CategoryNotFoundException;

/** The controller in Spring MVC only, with CollectService replaced by a mock. */
@WebMvcTest(CollectController.class)
class CollectControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CollectService collectService;

    @Test
    void answers202WithTheResult() throws Exception {
        when(collectService.collect("cs.LG", 7)).thenReturn(new CollectAccepted("f-1", "cs.LG", 3));

        mvc.perform(post("/api/categories/cs.LG/fetch").param("max", "7"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.fetchId").value("f-1"))
                .andExpect(jsonPath("$.category").value("cs.LG"))
                .andExpect(jsonPath("$.published").value(3));
    }

    @Test
    void maxDefaultsToTwenty() throws Exception {
        when(collectService.collect(anyString(), anyInt())).thenReturn(new CollectAccepted("f-1", "cs.LG", 0));

        mvc.perform(post("/api/categories/cs.LG/fetch")).andExpect(status().isAccepted());

        verify(collectService).collect("cs.LG", 20);
    }

    @Test
    void keepsTheDotInTheCategory() throws Exception {
        when(collectService.collect(anyString(), anyInt())).thenReturn(new CollectAccepted("f-1", "stat.ML", 0));

        mvc.perform(post("/api/categories/stat.ML/fetch")).andExpect(status().isAccepted());

        verify(collectService).collect("stat.ML", 20);
    }

    @Test
    void aMaxThatIsNotANumberNeverReachesTheService() throws Exception {
        mvc.perform(post("/api/categories/cs.LG/fetch").param("max", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_MAX"));

        verifyNoInteractions(collectService);
    }

    @Test
    void failuresFromTheServiceBecomeApiErrors() throws Exception {
        when(collectService.collect("xx.YY", 20)).thenThrow(new CategoryNotFoundException("xx.YY"));

        mvc.perform(post("/api/categories/xx.YY/fetch"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CATEGORY_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Category 'xx.YY' is not supported"));
    }
}
