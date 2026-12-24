package com.example.commerce.adapter.in.web.api.support.logging;

import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.SequenceInputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

/** 본문 앞부분을 미리 읽어 두고, 이후 처리에서 본문을 처음부터 다시 읽게 한다. */
class RereadableRequest extends HttpServletRequestWrapper {
    private final byte[] head;
    private final ServletInputStream inputStream;

    RereadableRequest(HttpServletRequest request, int headLength) throws IOException {
        super(request);
        this.head = request.getInputStream().readNBytes(headLength);
        this.inputStream =
                new BodyInputStream(new SequenceInputStream(new ByteArrayInputStream(head), request.getInputStream()));
    }

    byte[] head() {
        return head;
    }

    @Override
    public ServletInputStream getInputStream() {
        return inputStream;
    }

    @Override
    public BufferedReader getReader() {
        var encoding = getCharacterEncoding();
        var charset = encoding == null ? StandardCharsets.UTF_8 : Charset.forName(encoding);

        return new BufferedReader(new InputStreamReader(inputStream, charset));
    }

    private static final class BodyInputStream extends ServletInputStream {
        private final InputStream body;
        private boolean finished;

        private BodyInputStream(InputStream body) {
            this.body = body;
        }

        @Override
        public int read() throws IOException {
            var value = body.read();
            finished = value == -1;
            return value;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            var count = body.read(buffer, offset, length);
            finished = count == -1;
            return count;
        }

        @Override
        public boolean isFinished() {
            return finished;
        }

        @Override
        public boolean isReady() {
            return true;
        }

        @Override
        public void setReadListener(ReadListener listener) {
            throw new UnsupportedOperationException("비동기 본문 읽기는 지원하지 않습니다.");
        }
    }
}
