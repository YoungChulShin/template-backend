package com.example.commerce.adapter.in.web.api.support.logging;

import java.util.Optional;
import java.util.Set;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** JSON 본문을 개인정보를 가린 로그용 문자열로 바꾼다. */
class LogBodyFormatter {
    private static final int MAX_LENGTH = 2_000;
    private static final JsonMapper jsonMapper = JsonMapper.builder()
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    private final Set<String> maskedFields;

    LogBodyFormatter(Set<String> maskedFields) {
        this.maskedFields = Set.copyOf(maskedFields);
    }

    static boolean isJson(String contentType) {
        return contentType != null && contentType.contains("json");
    }

    /** 본문이 없거나 JSON이 아니면 비어 있다. */
    Optional<String> format(String contentType, byte[] content) {
        if (content.length == 0 || !isJson(contentType)) {
            return Optional.empty();
        }

        try {
            var body = jsonMapper.readTree(content);
            mask(body);

            var text = body.toString();
            return Optional.of(text.length() > MAX_LENGTH ? text.substring(0, MAX_LENGTH) + "...(생략)" : text);
        } catch (JacksonException exception) {
            // 해석하지 못한 본문은 개인정보를 가릴 수 없으므로 원문을 남기지 않는다.
            return Optional.of("(해석할 수 없는 JSON, " + content.length + "바이트)");
        }
    }

    private void mask(JsonNode node) {
        if (node instanceof ObjectNode object) {
            maskedFields.stream().filter(object::has).forEach(field -> object.put(field, "***"));
        }

        node.forEach(this::mask);
    }
}
