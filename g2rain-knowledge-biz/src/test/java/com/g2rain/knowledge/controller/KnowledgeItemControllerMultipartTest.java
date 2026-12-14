package com.g2rain.knowledge.controller;

import com.g2rain.knowledge.service.KnowledgeItemService;
import com.g2rain.knowledge.vo.KnowledgeImportResultVo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 确认 {@code KnowledgeItemApi#importItems} 的 {@code contentType} 在服务端等同于原 {@code consumes}。
 *
 * @author alpha
 * @since 2026/12/14
 */
@ExtendWith(MockitoExtension.class)
class KnowledgeItemControllerMultipartTest {

    @Mock
    private KnowledgeItemService knowledgeItemService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        KnowledgeItemController controller = new KnowledgeItemController();
        ReflectionTestUtils.setField(controller, "knowledgeItemService", knowledgeItemService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    void importItems_multipart_shouldHitController() throws Exception {
        when(knowledgeItemService.importItems(any(), any())).thenReturn(new KnowledgeImportResultVo());

        mockMvc.perform(multipart("/knowledge_item/import/items")
                .file(new MockMultipartFile("file", "items.csv", "text/csv", "k\n".getBytes())))
            .andExpect(status().isOk());

        verify(knowledgeItemService).importItems(any(), any());
    }

    @Test
    void importItems_json_shouldReturn415() throws Exception {
        mockMvc.perform(post("/knowledge_item/import/items")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isUnsupportedMediaType());

        verifyNoInteractions(knowledgeItemService);
    }
}
