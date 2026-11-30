package com.xerox3020.printplugin;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.Arrays;

public class IppClient {

    private static final String TAG = "IppClient";
    private static final int IPP_PORT = 631;
    private static final int CONNECT_TIMEOUT_MS = 5000;
    private static final int SOCKET_TIMEOUT_MS = 60000;

    public static class IppResult {
        public final boolean success;
        public final int statusCode;
        public final String message;

        IppResult(boolean success, int statusCode, String message) {
            this.success = success;
            this.statusCode = statusCode;
            this.message = message;
        }
    }

    public static IppResult sendPrintJob(String printerIp, byte[] urfData, String jobName) {
        PrintLog.i(TAG, "Sending IPP Print-Job to " + printerIp + ":" + IPP_PORT
                + " (" + urfData.length + " bytes, job: " + jobName + ")");

        try (Socket socket = new Socket()) {
            byte[] ippRequest = buildIppPrintJob(printerIp, urfData, jobName);

            socket.connect(new InetSocketAddress(printerIp, IPP_PORT), CONNECT_TIMEOUT_MS);
            socket.setSoTimeout(SOCKET_TIMEOUT_MS);

            String httpHeader = "POST /ipp/print HTTP/1.1\r\n"
                    + "Host: " + printerIp + "\r\n"
                    + "Content-Type: application/ipp\r\n"
                    + "Content-Length: " + ippRequest.length + "\r\n"
                    + "Connection: close\r\n"
                    + "\r\n";

            OutputStream out = socket.getOutputStream();
            out.write(httpHeader.getBytes());
            out.write(ippRequest);
            out.flush();

            // Read the full response (stop when complete or when the printer closes)
            InputStream in = socket.getInputStream();
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] chunk = new byte[4096];
            try {
                int n;
                while ((n = in.read(chunk)) != -1) {
                    buf.write(chunk, 0, n);
                    byte[] sofar = buf.toByteArray();
                    if (isResponseComplete(sofar, sofar.length)) break;
                }
            } catch (SocketTimeoutException e) {
                PrintLog.w(TAG, "Timeout while reading response; using what was received");
            }

            byte[] resp = buf.toByteArray();
            if (resp.length == 0) {
                PrintLog.e(TAG, "Empty response from printer");
                return new IppResult(false, -1, "Empty response from printer");
            }

            int headerEnd = indexOf(resp, resp.length, "\r\n\r\n", 0);
            String head = new String(resp, 0, headerEnd >= 0 ? headerEnd : Math.min(resp.length, 300));
            String statusLine = head.split("\r\n")[0];
            boolean httpOk = statusLine.startsWith("HTTP/") && statusLine.contains(" 200");

            byte[] body = new byte[0];
            if (headerEnd >= 0) {
                int start = headerEnd + 4;
                if (head.toLowerCase().contains("transfer-encoding: chunked")) {
                    body = decodeChunked(resp, start, resp.length);
                } else {
                    body = Arrays.copyOfRange(resp, start, resp.length);
                }
            }

            int ippStatus = -1;
            if (body.length >= 4) {
                ippStatus = ((body[2] & 0xFF) << 8) | (body[3] & 0xFF);
            }

            PrintLog.i(TAG, "Response: " + statusLine + ", body " + body.length
                    + " bytes, IPP status " + (ippStatus >= 0
                    ? String.format("0x%04x", ippStatus) : "unreadable"));

            if (httpOk && ippStatus >= 0 && ippStatus < 0x0100) {
                PrintLog.i(TAG, "IPP job accepted (status "
                        + String.format("0x%04x", ippStatus) + ")");
                return new IppResult(true, ippStatus, "Job accepted");
            } else if (httpOk && ippStatus < 0) {
                // Printer answered HTTP 200 but the IPP body could not be read.
                PrintLog.w(TAG, "HTTP 200 but IPP body unreadable; treating job as sent");
                return new IppResult(true, 0, "Job sent");
            } else {
                String msg = ippStatus >= 0
                        ? "IPP error: status " + String.format("0x%04x", ippStatus)
                        : "HTTP error: " + statusLine;
                PrintLog.e(TAG, msg);
                return new IppResult(false, ippStatus, msg);
            }
        } catch (IOException e) {
            PrintLog.e(TAG, "IPP send failed: " + e.getMessage(), e);
            return new IppResult(false, -1, e.getMessage());
        }
    }

    private static boolean isResponseComplete(byte[] data, int len) {
        int headerEnd = indexOf(data, len, "\r\n\r\n", 0);
        if (headerEnd < 0) return false;
        String headers = new String(data, 0, headerEnd).toLowerCase();
        int bodyLen = len - (headerEnd + 4);
        if (headers.contains("transfer-encoding: chunked")) {
            return len >= 5
                    && data[len - 5] == '0' && data[len - 4] == '\r'
                    && data[len - 3] == '\n' && data[len - 2] == '\r'
                    && data[len - 1] == '\n';
        }
        int contentLength = parseContentLength(headers);
        if (contentLength >= 0) return bodyLen >= contentLength;
        return false; // no length info: wait for the printer to close
    }

    private static int parseContentLength(String lowerHeaders) {
        int i = lowerHeaders.indexOf("content-length:");
        if (i < 0) return -1;
        int end = lowerHeaders.indexOf("\r\n", i);
        if (end < 0) end = lowerHeaders.length();
        try {
            return Integer.parseInt(lowerHeaders.substring(i + 15, end).trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static byte[] decodeChunked(byte[] data, int start, int end) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int pos = start;
        while (pos < end) {
            int lineEnd = indexOf(data, end, "\r\n", pos);
            if (lineEnd < 0) break;
            String sizeStr = new String(data, pos, lineEnd - pos).trim();
            int semi = sizeStr.indexOf(';');
            if (semi >= 0) sizeStr = sizeStr.substring(0, semi);
            int size;
            try {
                size = Integer.parseInt(sizeStr, 16);
            } catch (NumberFormatException e) {
                break;
            }
            if (size == 0) break;
            pos = lineEnd + 2;
            int take = Math.min(size, end - pos);
            if (take <= 0) break;
            out.write(data, pos, take);
            pos += size + 2;
        }
        return out.toByteArray();
    }

    private static int indexOf(byte[] data, int length, String pattern, int from) {
        byte[] p = pattern.getBytes();
        for (int i = from; i <= length - p.length; i++) {
            boolean match = true;
            for (int j = 0; j < p.length; j++) {
                if (data[i + j] != p[j]) { match = false; break; }
            }
            if (match) return i;
        }
        return -1;
    }

    static byte[] buildIppPrintJob(String printerIp, byte[] documentData, String jobName) {
        ByteArrayOutputStream req = new ByteArrayOutputStream();
        try {
            // IPP version 1.1
            req.write(new byte[]{0x01, 0x01});
            // Operation: Print-Job (0x0002)
            req.write(new byte[]{0x00, 0x02});
            // Request ID
            req.write(intToBytes(1));

            // Operation attributes tag
            req.write(0x01);
            writeIppString(req, (byte) 0x47, "attributes-charset", "utf-8");
            writeIppString(req, (byte) 0x48, "attributes-natural-language", "en");
            writeIppString(req, (byte) 0x45, "printer-uri",
                    "ipp://" + printerIp + "/ipp/print");
            writeIppString(req, (byte) 0x42, "requesting-user-name", "android-plugin");
            writeIppString(req, (byte) 0x42, "job-name", jobName);
            writeIppString(req, (byte) 0x49, "document-format", "image/urf");

            // End of attributes
            req.write(0x03);

            // Document data
            req.write(documentData);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        return req.toByteArray();
    }

    private static void writeIppString(ByteArrayOutputStream out, byte tag,
                                        String name, String value) throws IOException {
        out.write(tag);
        byte[] nameBytes = name.getBytes();
        out.write(shortToBytes(nameBytes.length));
        out.write(nameBytes);
        byte[] valueBytes = value.getBytes();
        out.write(shortToBytes(valueBytes.length));
        out.write(valueBytes);
    }

    private static byte[] intToBytes(int value) {
        return new byte[]{
                (byte) (value >> 24), (byte) (value >> 16),
                (byte) (value >> 8), (byte) value
        };
    }

    private static byte[] shortToBytes(int value) {
        return new byte[]{(byte) (value >> 8), (byte) value};
    }
}
