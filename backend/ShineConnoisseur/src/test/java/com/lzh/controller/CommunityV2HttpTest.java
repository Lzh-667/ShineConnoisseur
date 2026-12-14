package com.lzh.controller;

import com.lzh.config.WebExceptionAdvice;
import com.lzh.controller.admin.AdminCommunityController;
import com.lzh.dto.*;
import com.lzh.mapper.*;
import com.lzh.utils.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class CommunityV2HttpTest {
    @AfterEach void clear(){UserHolder.removeUser();AdminHolder.removeAdmin();}
    private void user(){var dto=new UserDTO();dto.setId(7L);UserHolder.setUser(dto);}

    @Test void settingsRejectCoercionAndUseOnlyCurrentUser() throws Exception {
        var mapper=mock(NotificationSettingsMapper.class);
        when(mapper.enabled(7)).thenReturn(null);
        var mvc=MockMvcBuilders.standaloneSetup(new NotificationSettingsController(mapper))
                .setControllerAdvice(new WebExceptionAdvice()).addInterceptors(new LoginInterceptor()).build();
        String path="/users/me/notification-settings";
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        user();mvc.perform(get(path)).andExpect(jsonPath("$.data.reviewPublishEnabled").value(true));
        for(String body:new String[]{"{}","null","{\"reviewPublishEnabled\":null}","{\"reviewPublishEnabled\":1}",
                "{\"reviewPublishEnabled\":\"false\"}","{\"reviewPublishEnabled\":false,\"userId\":2}"}) {
            user();mvc.perform(put(path).contentType("application/json").content(body)).andExpect(jsonPath("$.success").value(false));
        }
        user();mvc.perform(put(path).contentType("application/json").content("{\"reviewPublishEnabled\":false}"))
                .andExpect(jsonPath("$.success").value(true));
        verify(mapper).save(7L,false);
    }

    @Test void diagnosticsRejectNormalUsersAndUnsafeParameters() throws Exception {
        var mapper=mock(CommunityDiagnosticsMapper.class);
        var mvc=MockMvcBuilders.standaloneSetup(new AdminCommunityController(mapper))
                .addInterceptors(new AdminLoginInterceptor()).build();
        user();mvc.perform(get("/admins/community/dispatch-status")).andExpect(status().isUnauthorized());
        var admin=new AdminDTO(); admin.setId(1L); AdminHolder.setAdmin(admin);
        mvc.perform(get("/admins/community/publish-tasks").param("status","PENDING' OR 1=1"))
                .andExpect(jsonPath("$.success").value(false));
        AdminHolder.setAdmin(admin);
        mvc.perform(get("/admins/community/publish-tasks").param("limit","101"))
                .andExpect(jsonPath("$.success").value(false));
        verifyNoInteractions(mapper);
    }
}
