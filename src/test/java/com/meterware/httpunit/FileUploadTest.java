/*
 * SPDX-License-Identifier: MIT
 * See LICENSE file for details.
 *
 * Copyright 2000-2026 Russell Gold
 * Copyright 2021-2026 hazendaz
 */
package com.meterware.httpunit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.fail;

import com.meterware.httpunit.protocol.UploadFileSpec;
import com.meterware.pseudoserver.PseudoServlet;
import com.meterware.pseudoserver.WebResource;

import jakarta.activation.DataSource;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMultipart;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringReader;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

/**
 * A unit test of the file upload simulation capability.
 */
class FileUploadTest extends HttpUnitTest {

    /**
     * Instantiates a new file upload test.
     */
    FileUploadTest() {
    }

    /**
     * Parameters multipart encoding.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void parametersMultipartEncoding() throws Exception {
        defineResource("ListParams", new MimeEcho());
        defineWebPage("Default",
                "<form method=POST action = \"ListParams\" enctype=\"multipart/form-data\"> "
                        + "<Input type=text name=age value=12>" + "<Textarea name=comment>first\nsecond</textarea>"
                        + "<Input type=submit name=update value=age>" + "</form>");
        WebConversation wc = new WebConversation();
        WebRequest request = new GetMethodWebRequest(getHostPath() + "/Default.html");
        WebResponse simplePage = wc.getResponse(request);
        WebRequest formSubmit = simplePage.getForms()[0].getRequest();
        WebResponse encoding = wc.getResponse(formSubmit);
        assertEquals("http://dummy?age=12&comment=first%0D%0Asecond&update=age",
                "http://dummy?" + encoding.getText().trim());
    }

    /**
     * File parameter validation.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void fileParameterValidation() throws Exception {
        defineWebPage("Default", "<form method=POST action = \"ListParams\" enctype=\"multipart/form-data\"> "
                + "<Input type=file name=message>" + "<Input type=submit name=update value=age>" + "</form>");
        WebConversation wc = new WebConversation();
        WebRequest request = new GetMethodWebRequest(getHostPath() + "/Default.html");
        WebResponse simplePage = wc.getResponse(request);
        WebRequest formSubmit = simplePage.getForms()[0].getRequest();

        try {
            formSubmit.setParameter("message", "text/plain");
            fail("Should not allow setting of a file parameter to a text value");
        } catch (IllegalRequestParameterException e) {
        }
    }

    /**
     * Non file parameter validation.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void nonFileParameterValidation() throws Exception {
        Path file = Path.of("temp.html");

        defineWebPage("Default", "<form method=POST action = \"ListParams\" enctype=\"multipart/form-data\"> "
                + "<Input type=text name=message>" + "<Input type=submit name=update value=age>" + "</form>");
        WebConversation wc = new WebConversation();
        WebRequest request = new GetMethodWebRequest(getHostPath() + "/Default.html");
        WebResponse simplePage = wc.getResponse(request);
        WebRequest formSubmit = simplePage.getForms()[0].getRequest();

        try {
            formSubmit.selectFile("message", file.toFile());
            fail("Should not allow setting of a text parameter to a file value");
        } catch (IllegalRequestParameterException e) {
        }
    }

    /**
     * Url encoding file parameter validation.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void urlEncodingFileParameterValidation() throws Exception {
        Path file = Path.of("temp.html");

        defineWebPage("Default", "<form method=POST action = \"ListParams\"> " + "<Input type=file name=message>"
                + "<Input type=submit name=update value=age>" + "</form>");
        WebConversation wc = new WebConversation();
        WebRequest request = new GetMethodWebRequest(getHostPath() + "/Default.html");
        WebResponse simplePage = wc.getResponse(request);
        WebRequest formSubmit = simplePage.getForms()[0].getRequest();

        try {
            formSubmit.selectFile("message", file.toFile());
            fail("Should not allow setting of a file parameter in a form which specifies url-encoding");
        } catch (IllegalRequestParameterException e) {
        }
    }

    /**
     * File multipart encoding.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void fileMultipartEncoding() throws Exception {
        Path file = Path.of("temp.txt");
        BufferedWriter fw = Files.newBufferedWriter(file);
        PrintWriter pw = new PrintWriter(fw);
        pw.println("Not much text");
        pw.println("But two lines");
        pw.close();

        defineResource("ListParams", new MimeEcho());
        defineWebPage("Default", "<form method=POST action = \"ListParams\" enctype=\"multipart/form-data\"> "
                + "<Input type=file name=message>" + "<Input type=submit name=update value=age>" + "</form>");
        WebConversation wc = new WebConversation();
        WebRequest request = new GetMethodWebRequest(getHostPath() + "/Default.html");
        WebResponse simplePage = wc.getResponse(request);
        WebRequest formSubmit = simplePage.getForms()[0].getRequest();
        formSubmit.selectFile("message", file.toFile());
        WebResponse encoding = wc.getResponse(formSubmit);
        assertEquals("text/plain:message.name=temp.txt&message.lines=2&update=age", encoding.getText().trim());

        file.toFile().delete();
    }

    /**
     * Tests for bug report 2822957.
     *
     * @throws Exception
     *             if an error occurs
     *
     * @see <a href="https://sourceforge.net/tracker/?func=detail&amp;aid=2822957&amp;group_id=6550&amp;atid=106550">Bug
     *      report 2822957</a>
     */
    @Test
    void removeFileParameter() throws Exception {
        Path file = Path.of("temp.txt");
        BufferedWriter fw = Files.newBufferedWriter(file);
        PrintWriter pw = new PrintWriter(fw);
        pw.println("Not much text");
        pw.println("But two lines");
        pw.close();

        defineWebPage("Default", "<form method=POST action = \"ListParams\" enctype=\"multipart/form-data\"> "
                + "<Input type=file name=message>" + "<Input type=submit name=update value=age>" + "</form>");
        WebConversation wc = new WebConversation();
        WebRequest request = new GetMethodWebRequest(getHostPath() + "/Default.html");
        WebResponse simplePage = wc.getResponse(request);
        WebForm formSubmit = simplePage.getForms()[0];
        formSubmit.setParameter("message", file.toFile());
        formSubmit.removeParameter("message");

        file.toFile().delete();
    }

    /**
     * Multi file submit.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void multiFileSubmit() throws Exception {
        Path file = Path.of("temp.txt");
        BufferedWriter fw = Files.newBufferedWriter(file);
        PrintWriter pw = new PrintWriter(fw);
        pw.println("Not much text");
        pw.println("But two lines");
        pw.close();

        Path file2 = Path.of("temp2.txt");
        fw = Files.newBufferedWriter(file2);
        pw = new PrintWriter(fw);
        pw.println("Even less text on one line");
        pw.close();

        defineResource("ListParams", new MimeEcho());
        defineWebPage("Default",
                "<form method=POST action = \"ListParams\" enctype=\"multipart/form-data\"> "
                        + "<Input type=file name=message>" + "<Input type=file name=message>"
                        + "<Input type=submit name=update value=age>" + "</form>");
        WebConversation wc = new WebConversation();
        WebRequest request = new GetMethodWebRequest(getHostPath() + "/Default.html");
        WebResponse simplePage = wc.getResponse(request);
        WebRequest formSubmit = simplePage.getForms()[0].getRequest();
        formSubmit.setParameter("message", new UploadFileSpec[] { new UploadFileSpec(file.toFile()),
                new UploadFileSpec(file2.toFile(), "text/more") });
        WebResponse encoding = wc.getResponse(formSubmit);
        assertEquals(
                "text/plain:message.name=temp.txt&message.lines=2&text/more:message.name=temp2.txt&message.lines=1&update=age",
                encoding.getText().trim());

        file.toFile().delete();
        file2.toFile().delete();
    }

    /**
     * Illegal multi file submit.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void illegalMultiFileSubmit() throws Exception {
        Path file = Path.of("temp.txt");
        BufferedWriter fw = Files.newBufferedWriter(file);
        PrintWriter pw = new PrintWriter(fw);
        pw.println("Not much text");
        pw.println("But two lines");
        pw.close();

        Path file2 = Path.of("temp2.txt");
        fw = Files.newBufferedWriter(file2);
        pw = new PrintWriter(fw);
        pw.println("Even less text on one line");
        pw.close();

        defineResource("ListParams", new MimeEcho());
        defineWebPage("Default", "<form method=POST action = \"ListParams\" enctype=\"multipart/form-data\"> "
                + "<Input type=file name=message>" + "<Input type=submit name=update value=age>" + "</form>");
        WebConversation wc = new WebConversation();
        WebRequest request = new GetMethodWebRequest(getHostPath() + "/Default.html");
        WebResponse simplePage = wc.getResponse(request);
        WebRequest formSubmit = simplePage.getForms()[0].getRequest();
        try {
            formSubmit.setParameter("message", new UploadFileSpec[] { new UploadFileSpec(file.toFile()),
                    new UploadFileSpec(file2.toFile(), "text/more") });
            fail("Permitted two files on a single file parameter");
        } catch (IllegalRequestParameterException e) {
        }

        file.toFile().delete();
        file2.toFile().delete();
    }

    /**
     * Input stream as file.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void inputStreamAsFile() throws Exception {
        ByteArrayInputStream bais = new ByteArrayInputStream(
                "Not much text\nBut two lines\n".getBytes(StandardCharsets.UTF_8));

        defineResource("ListParams", new MimeEcho());
        defineWebPage("Default", "<form method=POST action = \"ListParams\" enctype=\"multipart/form-data\"> "
                + "<Input type=file name=message>" + "<Input type=submit name=update value=age>" + "</form>");
        WebConversation wc = new WebConversation();
        WebRequest request = new GetMethodWebRequest(getHostPath() + "/Default.html");
        WebResponse simplePage = wc.getResponse(request);
        WebRequest formSubmit = simplePage.getForms()[0].getRequest();
        formSubmit.selectFile("message", "temp.txt", bais, "text/plain");
        WebResponse encoding = wc.getResponse(formSubmit);
        assertEquals("text/plain:message.name=temp.txt&message.lines=2&update=age", encoding.getText().trim());
    }

    /**
     * File upload without form.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void fileUploadWithoutForm() throws Exception {
        ByteArrayInputStream bais = new ByteArrayInputStream(
                "Not much text\nBut two lines\n".getBytes(StandardCharsets.UTF_8));

        defineResource("ListParams", new MimeEcho());
        WebConversation wc = new WebConversation();
        PostMethodWebRequest formSubmit = new PostMethodWebRequest(getHostPath() + "/ListParams",
                /* mime-encoded */ true);
        formSubmit.selectFile("message", "temp.txt", bais, "text/plain");
        WebResponse encoding = wc.getResponse(formSubmit);
        assertEquals("text/plain:message.name=temp.txt&message.lines=2", encoding.getText().trim());
    }

    /**
     * test the file content type for a given file.
     *
     * @param file
     *            the file
     * @param contentType
     *            the content type
     * @param expected
     *            the expected
     *
     * @throws Exception
     *             the exception
     */
    protected void doTestFileContentType(File file, String contentType, String expected) throws Exception {
        defineResource("ListParams", new MimeEcho());
        defineWebPage("Default", "<form method=POST action = \"ListParams\" enctype=\"multipart/form-data\"> "
                + "<Input type=file name=message>" + "</form>");
        WebConversation wc = new WebConversation();
        WebRequest request = new GetMethodWebRequest(getHostPath() + "/Default.html");
        WebResponse simplePage = wc.getResponse(request);
        WebRequest formSubmit = simplePage.getForms()[0].getRequest();
        if (contentType == null) {
            formSubmit.selectFile("message", file);
        } else {
            formSubmit.selectFile("message", file, contentType);
        }
        WebResponse encoding = wc.getResponse(formSubmit);
        assertEquals(expected, encoding.getText().trim(), expected);

        file.delete();
    }

    /**
     * create a file from the given byte contents.
     *
     * @param name
     *            - the name of the file
     * @param content
     *            - the bytes to use as content
     *
     * @return the file
     *
     * @throws Exception
     *             the exception
     */
    private File createFile(String name, byte[] content) throws Exception {
        Path file = Path.of(name);
        OutputStream fos = Files.newOutputStream(file);
        fos.write(content, 0, content.length);
        fos.close();
        return file.toFile();
    }

    /**
     * test the file content type for several file types e.g. a gif image modified for patch 1415415
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void fileContentType() throws Exception {
        File file = createFile("temp.gif", new byte[] { 1, 2, 3, 4, 0x7f, 0x23 });
        doTestFileContentType(file, null, "image/gif:message.name=temp.gif&message.lines=1");
        file = createFile("1x1.tif", new byte[] { (byte) 0x03, (byte) 0x00, (byte) 0x01, (byte) 0x00, (byte) 0x00,
                (byte) 0x00, (byte) 0x01, (byte) 0x00, (byte) 0x00, (byte) 0x00, (byte) 0x01, (byte) 0x01, (byte) 0x03,
                (byte) 0x00, (byte) 0x01, (byte) 0x00, (byte) 0x00, (byte) 0x00, (byte) 0x01, (byte) 0x00, (byte) 0x00,
                (byte) 0x00, (byte) 0x02, (byte) 0x01, (byte) 0x03, (byte) 0x00, (byte) 0x03, (byte) 0x00, (byte) 0x00,
                (byte) 0x00, (byte) 0x8A, (byte) 0x00, (byte) 0x00, (byte) 0x00, (byte) 0x03, (byte) 0x01, (byte) 0x03,
                (byte) 0x00, (byte) 0x01, (byte) 0x00, (byte) 0x00, (byte) 0x00, (byte) 0x01, (byte) 0x00, (byte) 0x00,
                (byte) 0x00, (byte) 0x06, (byte) 0x01, (byte) 0x03, (byte) 0x00, (byte) 0x01, (byte) 0x00, (byte) 0x00,
                (byte) 0x00, (byte) 0x02, (byte) 0x00, (byte) 0x00, (byte) 0x00, (byte) 0x11, (byte) 0x01, (byte) 0x04,
                (byte) 0x00, (byte) 0x01, (byte) 0x00, (byte) 0x00, (byte) 0x00, (byte) 0x08, (byte) 0x00, (byte) 0x00,
                (byte) 0x00, (byte) 0x15, (byte) 0x01, (byte) 0x03, (byte) 0x00, (byte) 0x01, (byte) 0x00, (byte) 0x00,
                (byte) 0x00, (byte) 0x03, (byte) 0x00, (byte) 0x00, (byte) 0x00, (byte) 0x16, (byte) 0x01, (byte) 0x04,
                (byte) 0x00, (byte) 0x01, (byte) 0x00, (byte) 0x00, (byte) 0x00, (byte) 0x01, (byte) 0x00, (byte) 0x00,
                (byte) 0x00, (byte) 0x17, (byte) 0x01, (byte) 0x04, (byte) 0x00, (byte) 0x01, (byte) 0x00, (byte) 0x00,
                (byte) 0x00, (byte) 0x03, (byte) 0x00, (byte) 0x00, (byte) 0x00, (byte) 0x1C, (byte) 0x01, (byte) 0x03,
                (byte) 0x00, (byte) 0x01, (byte) 0x00, (byte) 0x00, (byte) 0x00, (byte) 0x01, (byte) 0x00, (byte) 0x00,
                (byte) 0x00, (byte) 0x00, (byte) 0x00, (byte) 0x00, (byte) 0x00, (byte) 0x08, (byte) 0x00, (byte) 0x08,
                (byte) 0x00, (byte) 0x08 });
        doTestFileContentType(file, null, "image/tiff:message.name=1x1.tif&message.lines=1");
    }

    /**
     * test the file content type for some ".new" file
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void specifiedFileContentType() throws Exception {
        File file = createFile("temp.new", new byte[] { 1, 2, 3, 4, 0x7f, 0x23 });
        doTestFileContentType(file, "x-application/new", "x-application/new:message.name=temp.new&message.lines=1");
    }

    /**
     * test submitting a file by Martin Burchell, Aptivate for BR 2034998.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void submitFile() throws Exception {
        defineResource("ListParams", new MimeEcho());
        defineWebPage("Default", "<form method=POST action = \"ListParams\" enctype=\"multipart/form-data\"> "
                + "<Input type=file name=message>" + "</form>");
        WebConversation wc = new WebConversation();
        WebRequest request = new GetMethodWebRequest(getHostPath() + "/Default.html");
        WebResponse simplePage = wc.getResponse(request);

        WebForm form = simplePage.getForms()[0];
        assertNotNull(form);

        Path file = Path.of("temp.txt");
        BufferedWriter fw = Files.newBufferedWriter(file);
        PrintWriter pw = new PrintWriter(fw);
        pw.println("Not much text");
        pw.println("But two lines");
        pw.close();

        form.setParameter("message", new UploadFileSpec[] { new UploadFileSpec(file.toFile()) });
        form.submit();

        file.toFile().delete();
    }
}

/**
 * The Class ByteArrayDataSource.
 */
class ByteArrayDataSource implements DataSource {
    /**
     * Instantiates a new byte array data source.
     *
     * @param contentType
     *            the content type
     * @param body
     *            the body
     */
    ByteArrayDataSource(String contentType, byte[] body) {
        _contentType = contentType;
        _inputStream = new ByteArrayInputStream(body);
    }

    @Override
    public java.io.InputStream getInputStream() {
        return _inputStream;
    }

    @Override
    public java.io.OutputStream getOutputStream() throws IOException {
        throw new IOException();
    }

    @Override
    public java.lang.String getContentType() {
        return _contentType;
    }

    @Override
    public java.lang.String getName() {
        return "test";
    }

    /** The content type. */
    private String _contentType;
    /** The input stream. */
    private InputStream _inputStream;

}

/**
 * The Class MimeEcho.
 */
class MimeEcho extends PseudoServlet {
    /**
     * Instantiates a new mime echo.
     */
    MimeEcho() {
    }

    @Override
    public WebResource getPostResponse() {
        StringBuilder sb = new StringBuilder();
        try {
            String contentType = getHeader("Content-Type");
            DataSource ds = new ByteArrayDataSource(contentType, getBody());
            MimeMultipart mm = new MimeMultipart(ds);
            int numParts = mm.getCount();
            for (int i = 0; i < numParts; i++) {
                appendPart(sb, (MimeBodyPart) mm.getBodyPart(i));
                if (i < numParts - 1) {
                    sb.append('&');
                }
            }
        } catch (MessagingException | IOException e) {
            e.printStackTrace();
            sb.append("Oops: ").append(e);
        }

        return new WebResource(sb.toString(), "text/plain");
    }

    /**
     * Append part.
     *
     * @param sb
     *            the sb
     * @param mbp
     *            the mbp
     *
     * @throws IOException
     *             the io exception
     * @throws MessagingException
     *             the messaging exception
     */
    private void appendPart(StringBuilder sb, MimeBodyPart mbp) throws IOException, MessagingException {
        String[] disposition = mbp.getHeader("Content-Disposition");
        String name = getHeaderAttribute(disposition[0], "name");
        if (mbp.getFileName() == null) {
            appendFieldValue(name, sb, mbp);
        } else {
            sb.append(mbp.getContentType()).append(':');
            appendFileSpecs(name, sb, mbp);
        }
    }

    /**
     * Append field value.
     *
     * @param parameterName
     *            the parameter name
     * @param sb
     *            the sb
     * @param mbp
     *            the mbp
     *
     * @throws IOException
     *             the io exception
     * @throws MessagingException
     *             the messaging exception
     */
    private void appendFieldValue(String parameterName, StringBuilder sb, MimeBodyPart mbp)
            throws IOException, MessagingException {
        sb.append(parameterName).append("=")
                .append(URLEncoder.encode(mbp.getContent().toString(), StandardCharsets.UTF_8));
    }

    /**
     * Append file specs.
     *
     * @param parameterName
     *            the parameter name
     * @param sb
     *            the sb
     * @param mbp
     *            the mbp
     *
     * @throws IOException
     *             the io exception
     * @throws MessagingException
     *             the messaging exception
     */
    private void appendFileSpecs(String parameterName, StringBuilder sb, MimeBodyPart mbp)
            throws IOException, MessagingException {
        String filename = mbp.getFileName();
        filename = filename.substring(filename.lastIndexOf(File.separator) + 1);
        BufferedReader br = new BufferedReader(new StringReader(mbp.getContent().toString()));
        int numLines = 0;
        while (br.readLine() != null) {
            numLines++;
        }

        sb.append(parameterName).append(".name=").append(filename).append("&");
        sb.append(parameterName).append(".lines=").append(numLines);
    }

    /**
     * Get header attribute.
     *
     * @param headerValue
     *            the header value
     * @param attributeName
     *            the attribute name
     *
     * @return the string
     */
    private String getHeaderAttribute(String headerValue, String attributeName) {
        // Split into tokens, keeping the ";" and "=" delimiters as their own tokens.
        String[] tokens = headerValue.split("(?<=[;=])|(?=[;=])");

        int state = 0;
        String name = "";
        for (String token : tokens) {
            if (token.isEmpty()) {
                continue;
            }
            if (token.equals(";")) {
                state = 1; // next token is attribute name
            } else if (token.equals("=")) {
                if (state == 1) {
                    state = 2; // next token is attribute value
                } else {
                    state = 0; // reset and keep looking
                }
            } else if (state == 1) {
                name = token.trim();
            } else if (state == 2 && name.equalsIgnoreCase(attributeName)) {
                return stripQuotes(token.trim());
            }
        }
        return "";
    }

    /**
     * Strip quotes.
     *
     * @param value
     *            the value
     *
     * @return the string
     */
    private String stripQuotes(String value) {
        if (value.startsWith("\"") && value.endsWith("\"")) {
            return value.substring(1, value.length() - 1);
        }
        return value;
    }

}
