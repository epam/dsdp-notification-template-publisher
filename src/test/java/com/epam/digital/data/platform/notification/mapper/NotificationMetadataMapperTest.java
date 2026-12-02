/*
 * Copyright 2026 EPAM Systems.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.epam.digital.data.platform.notification.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.epam.digital.data.platform.notification.dto.client.NotificationTemplateAttributeDto;
import com.epam.digital.data.platform.notification.dto.client.SaveNotificationTemplateInputDto;
import com.epam.digital.data.platform.notification.model.NotificationYamlObject;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class NotificationMetadataMapperTest {

    @Test
    @DisplayName("toSaveNotificationTemplateInputDto: happy path with non-empty attributes map")
    void toSaveNotificationTemplateInputDto_happyPath() {
        var attributes = new LinkedHashMap<String, String>();
        attributes.put("firstName", "John");
        attributes.put("lastName", "Doe");

        var src = NotificationYamlObject.builder()
                .title("Test title")
                .attributes(attributes)
                .build();

        SaveNotificationTemplateInputDto result =
                NotificationMetadataMapper.toSaveNotificationTemplateInputDto(src);

        assertThat(result).isNotNull();
        assertThat(result.getTitle()).isEqualTo("Test title");
        assertThat(result.getAttributes()).hasSize(2);
        assertThat(result.getAttributes())
                .extracting(NotificationTemplateAttributeDto::getName)
                .containsExactlyInAnyOrder("firstName", "lastName");
        assertThat(result.getAttributes())
                .extracting(NotificationTemplateAttributeDto::getValue)
                .containsExactlyInAnyOrder("John", "Doe");
    }

    @Test
    @DisplayName("toSaveNotificationTemplateInputDto: attributes map is null -> empty list")
    void toSaveNotificationTemplateInputDto_nullAttributes() {
        var src = NotificationYamlObject.builder()
                .title("Title without attributes")
                .attributes(null)
                .build();

        SaveNotificationTemplateInputDto result =
                NotificationMetadataMapper.toSaveNotificationTemplateInputDto(src);

        assertThat(result).isNotNull();
        assertThat(result.getTitle()).isEqualTo("Title without attributes");
        assertThat(result.getAttributes()).isEmpty();
    }

    @Test
    @DisplayName("toSaveNotificationTemplateInputDto: attributes map is empty -> empty list")
    void toSaveNotificationTemplateInputDto_emptyAttributes() {
        var src = NotificationYamlObject.builder()
                .title("Title with empty attributes")
                .attributes(Map.of())
                .build();

        SaveNotificationTemplateInputDto result =
                NotificationMetadataMapper.toSaveNotificationTemplateInputDto(src);

        assertThat(result).isNotNull();
        assertThat(result.getTitle()).isEqualTo("Title with empty attributes");
        assertThat(result.getAttributes()).isEmpty();
    }
}