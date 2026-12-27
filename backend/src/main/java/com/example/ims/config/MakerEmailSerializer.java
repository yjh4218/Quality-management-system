package com.example.ims.config;

import com.example.ims.util.EmailMask;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import java.io.IOException;
import java.util.function.BooleanSupplier;

/** 응답을 쓰는 동안에만 주소를 가린다. 저장된 값, 발송, 내부 처리에는 영향이 없다. */
public class MakerEmailSerializer extends JsonSerializer<String> {

    static final String HIDE = MakerEmailSerializer.class.getName() + ".hide";

    @Override
    public void serialize(String value, JsonGenerator gen, SerializerProvider serializers) throws IOException {
        RequestAttributes request = RequestContextHolder.getRequestAttributes();
        Object hide = request == null ? null : request.getAttribute(HIDE, RequestAttributes.SCOPE_REQUEST);
        gen.writeString(hide instanceof BooleanSupplier check && check.getAsBoolean()
                ? EmailMask.partial(value) : value);
    }
}
