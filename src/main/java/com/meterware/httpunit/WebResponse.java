/*
 * SPDX-License-Identifier: MIT
 * See LICENSE file for details.
 *
 * Copyright 2000-2026 Russell Gold
 * Copyright 2021-2026 hazendaz
 */
package com.meterware.httpunit;

import com.meterware.httpunit.cookies.CookieJar;
import com.meterware.httpunit.cookies.CookieSource;
import com.meterware.httpunit.dom.DomWindow;
import com.meterware.httpunit.dom.DomWindowProxy;
import com.meterware.httpunit.dom.HTMLDocumentImpl;
import com.meterware.httpunit.dom.HTMLElementImpl;
import com.meterware.httpunit.protocol.MessageBody;
import com.meterware.httpunit.scripting.NamedDelegate;
import com.meterware.httpunit.scripting.ScriptableDelegate;
import com.meterware.httpunit.scripting.ScriptingHandler;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLConnection;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.charset.UnsupportedCharsetException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.GZIPInputStream;

import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

/**
 * A response to a web request from a web server.
 **/
public abstract class WebResponse implements HTMLSegment, CookieSource, DomWindowProxy {

    /** The Constant HTML_CONTENT. */
    private static final String HTML_CONTENT = "text/html";

    /** The Constant XHTML_CONTENT. */
    private static final String XHTML_CONTENT = "application/xhtml+xml";

    /** The Constant FAUX_XHTML_CONTENT. */
    private static final String FAUX_XHTML_CONTENT = "text/xhtml";
    // [ 1281655 ] [patch] allow text/xml to be parsed as html
    /** The Constant XML_CONTENT. */
    // testTraversal test changed after positive reply by Russell
    private static final String XML_CONTENT = "text/xml";

    /** The valid content types. */
    // the list of valid content Types
    private static String[] validContentTypes = { HTML_CONTENT, XHTML_CONTENT, FAUX_XHTML_CONTENT, XML_CONTENT };

    /** The Constant UNINITIALIZED_INT. */
    private static final int UNINITIALIZED_INT = -2;

    /** The Constant UNKNOWN_LENGTH_TIMEOUT. */
    private static final int UNKNOWN_LENGTH_TIMEOUT = 500;

    /** The Constant UNKNOWN_LENGTH_RETRY_INTERVAL. */
    private static final int UNKNOWN_LENGTH_RETRY_INTERVAL = 10;

    /** The frame. */
    private FrameSelector _frame;

    /** The with parse. */
    // allow to switch off parsing e.g. for method="HEAD"
    private boolean _withParse = true;

    /** The base target. */
    private String _baseTarget;

    /** The refresh header. */
    private String _refreshHeader;

    /** The base URL. */
    private URL _baseURL;

    /** The parsing page. */
    private boolean _parsingPage;

    /**
     * is parsing on?.
     *
     * @return true if parsing is enabled
     */
    public boolean isWithParse() {
        return _withParse;
    }

    /**
     * set the parsing switch.
     *
     * @param doParse
     *            the new with parse
     */
    public void setWithParse(boolean doParse) {
        _withParse = doParse;
    }

    /**
     * Returns a web response built from a URL connection. Provided to allow access to WebResponse parsing without using
     * a WebClient.
     *
     * @param connection
     *            the connection
     *
     * @return the web response
     *
     * @throws IOException
     *             Signals that an I/O exception has occurred.
     * @throws URISyntaxException
     *             the URI syntax exception
     */
    public static WebResponse newResponse(URLConnection connection) throws IOException, URISyntaxException {
        return new HttpWebResponse(null, FrameSelector.TOP_FRAME, connection.getURL(), connection,
                HttpUnitOptions.getExceptionsThrownOnErrorStatus());
    }

    /**
     * Returns true if the response is HTML.
     *
     * @return true if the contenType fits
     **/
    public boolean isHTML() {
        boolean result = false;
        // check the different content types
        for (String validContentType : validContentTypes) {
            result = getContentType().equalsIgnoreCase(validContentType);
            if (result) {
                break;
            }
        } // for
        return result;
    }

    /**
     * Returns the URL which invoked this response.
     **/
    @Override
    public URL getURL() {
        return _pageURL;
    }

    /**
     * Returns the title of the page.
     *
     * @return the title
     *
     * @throws SAXException
     *             thrown if there is an error parsing this response
     */
    public String getTitle() throws SAXException {
        return getReceivedPage().getTitle();
    }

    /**
     * Returns the stylesheet linked in the head of the page. &lt;code&gt; &lt;link type="text/css" rel="stylesheet"
     * href="/mystyle.css" /&gt; &lt;/code&gt; will return "/mystyle.css".
     *
     * @return the external style sheet
     *
     * @throws SAXException
     *             thrown if there is an error parsing this response
     */
    public String getExternalStyleSheet() throws SAXException {
        return getReceivedPage().getExternalStyleSheet();
    }

    /**
     * Retrieves the "content" of the meta tags for a key pair attribute-attributeValue. &lt;code&gt; &lt;meta
     * name="robots" content="index" /&gt; &lt;meta name="robots" content="follow" /&gt; &lt;meta http-equiv="Expires"
     * content="now" /&gt; &lt;/code&gt; this can be used like this &lt;code&gt; getMetaTagContent("name","robots") will
     * return { "index","follow" } getMetaTagContent("http-equiv","Expires") will return { "now" } &lt;/code&gt;
     *
     * @param attribute
     *            the attribute
     * @param attributeValue
     *            the attribute value
     *
     * @return the meta tag content
     *
     * @throws SAXException
     *             thrown if there is an error parsing this response
     */
    public String[] getMetaTagContent(String attribute, String attributeValue) throws SAXException {
        return getReceivedPage().getMetaTagContent(attribute, attributeValue);
    }

    /**
     * Returns the name of the frame containing this page.
     *
     * @return the frame name
     */
    public String getFrameName() {
        return _frame.getName();
    }

    /**
     * Sets the frame.
     *
     * @param frame
     *            the new frame
     */
    void setFrame(FrameSelector frame) {
        if (!_frame.getName().equals(frame.getName())) {
            throw new IllegalArgumentException("May not modify the frame name");
        }
        _frame = frame;
    }

    /**
     * Returns the frame containing this page.
     *
     * @return the frame
     */
    FrameSelector getFrame() {
        return _frame;
    }

    /**
     * Returns a request to refresh this page, if any. This request will be defined by a meta tag in the header. If no
     * tag exists, will return null.
     *
     * @return the refresh request
     */
    public WebRequest getRefreshRequest() {
        readRefreshRequest();
        return _refreshRequest;
    }

    /**
     * Returns the delay before normally following the request to refresh this page, if any. This request will be
     * defined by a meta tag in the header. If no tag exists, will return zero.
     *
     * @return the refresh delay
     */
    public int getRefreshDelay() {
        readRefreshRequest();
        return _refreshDelay;
    }

    /**
     * Returns the response code associated with this response.
     *
     * @return the response code
     */
    public abstract int getResponseCode();

    /**
     * Returns the response message associated with this response.
     *
     * @return the response message
     */
    public abstract String getResponseMessage();

    /**
     * Returns the content length of this response.
     *
     * @return the content length, if known, or -1.
     */
    public int getContentLength() {
        if (_contentLength == UNINITIALIZED_INT) {
            String length = getHeaderField("Content-Length");
            _contentLength = length == null ? -1 : Integer.parseInt(length);
        }
        return _contentLength;
    }

    /**
     * Returns the content type of this response.
     *
     * @return the content type
     */
    public String getContentType() {
        if (_contentType == null) {
            readContentTypeHeader();
        }
        return _contentType;
    }

    /**
     * Returns the character set used in this response.
     *
     * @return the character set
     */
    public String getCharacterSet() {
        if (_characterSet == null) {
            readContentTypeHeader();
            if (_characterSet == null) {
                setCharacterSet(getHeaderField("Charset"));
            }
            if (_characterSet == null) {
                setCharacterSet(HttpUnitOptions.getDefaultCharacterSet());
            }
        }
        return _characterSet;
    }

    /**
     * Returns a list of new cookie names defined as part of this response.
     *
     * @return the new cookie names
     */
    public String[] getNewCookieNames() {
        return getCookieJar().getCookieNames();
    }

    /**
     * Returns the new cookie value defined as part of this response.
     *
     * @param name
     *            the name
     *
     * @return the new cookie value
     */
    public String getNewCookieValue(String name) {
        return getCookieJar().getCookieValue(name);
    }

    /**
     * Returns the names of the header fields found in the response.
     *
     * @return the header field names
     */
    public abstract String[] getHeaderFieldNames();

    /**
     * Returns the value for the specified header field. If no such field is defined, will return null. If more than one
     * header is defined for the specified name, returns only the first found.
     *
     * @param fieldName
     *            the field name
     *
     * @return the header field
     */
    public abstract String getHeaderField(String fieldName);

    /**
     * Returns the actual byte stream of the response e.g. for download results
     *
     * @return the byte array read for this response
     *
     * @throws IOException
     *             Signals that an I/O exception has occurred.
     * @throws URISyntaxException
     *             the URI syntax exception
     */
    public byte[] getBytes() throws IOException, URISyntaxException {
        if (_responseText == null) {
            loadResponseText();
        }
        return _bytes;
    }

    /**
     * Returns the text of the response (excluding headers) as a string. Use this method in preference to 'toString'
     * which may be used to represent internal state of this object.
     *
     * @return the response text
     *
     * @throws IOException
     *             Signals that an I/O exception has occurred.
     * @throws URISyntaxException
     *             the URI syntax exception
     */
    public String getText() throws IOException, URISyntaxException {
        if (_responseText == null) {
            loadResponseText();
        }
        return _responseText;
    }

    /**
     * Returns a buffered input stream for reading the contents of this reply.
     *
     * @return the input stream
     *
     * @throws IOException
     *             Signals that an I/O exception has occurred.
     * @throws URISyntaxException
     *             the URI syntax exception
     */
    public InputStream getInputStream() throws IOException, URISyntaxException {
        if (_inputStream == null) {
            _inputStream = new ByteArrayInputStream(getText().getBytes(StandardCharsets.UTF_8));
        }
        return _inputStream;
    }

    /**
     * Returns the names of the frames found in the page in the order in which they appear.
     *
     * @return the frame names
     *
     * @throws SAXException
     *             thrown if there is an error parsing this response
     */
    public String[] getFrameNames() throws SAXException {
        WebFrame[] frames = getFrames();
        String[] result = new String[frames.length];
        for (int i = 0; i < result.length; i++) {
            result[i] = frames[i].getFrameName();
        }

        return result;
    }

    /**
     * Returns the frames found in the page in the order in which they appear.
     *
     * @return the frame selectors
     *
     * @throws SAXException
     *             thrown if there is an error parsing this response
     */
    FrameSelector[] getFrameSelectors() throws SAXException {
        WebFrame[] frames = getFrames();
        FrameSelector[] result = new FrameSelector[frames.length];
        for (int i = 0; i < result.length; i++) {
            result[i] = frames[i].getSelector();
        }

        return result;
    }

    /**
     * Returns the contents of the specified subframe of this frameset response.
     *
     * @param subFrameName
     *            the name of the desired frame as defined in the frameset.
     *
     * @return the subframe contents
     */
    public WebResponse getSubframeContents(String subFrameName) {
        if (_window == null) {
            throw new NoSuchFrameException(subFrameName);
        }
        return _window.getSubframeContents(_frame, subFrameName);
    }

    // ---------------------- HTMLSegment methods -----------------------------

    /**
     * Returns the HTMLElement with the specified ID.
     *
     * @throws SAXException
     *             thrown if there is an error parsing the response.
     */
    @Override
    public HTMLElement getElementWithID(String id) throws SAXException {
        return getReceivedPage().getElementWithID(id);
    }

    /**
     * return the HTMLElements with the specified tag name.
     *
     * @param tagName
     *            e.g. "div" or "table"
     *
     * @return a list of all HTMLElements with that tag name
     *
     * @throws SAXException
     *             the SAX exception
     */
    public HTMLElement[] getElementsByTagName(String tagName) throws SAXException {
        return getReceivedPage().getElementsByTagName(getDOM(), tagName);
    }

    /**
     * Returns a list of HTML element names contained in this HTML section.
     */
    @Override
    public String[] getElementNames() throws SAXException {
        return getReceivedPage().getElementNames();
    }

    /**
     * Returns the HTMLElements found in this segment with the specified name.
     */
    @Override
    public HTMLElement[] getElementsWithName(String name) throws SAXException {
        return getReceivedPage().getElementsWithName(name);
    }

    /**
     * Returns the HTMLElements found in this segment with the specified class.
     *
     * @param className
     *            the class name
     *
     * @return the elements with class name
     *
     * @throws SAXException
     *             the SAX exception
     */
    public HTMLElement[] getElementsWithClassName(String className) throws SAXException {
        return getReceivedPage().getElementsWithClassName(className);
    }

    /**
     * Returns the HTMLElements found with the specified attribute value.
     */
    @Override
    public HTMLElement[] getElementsWithAttribute(String name, String value) throws SAXException {
        return getReceivedPage().getElementsWithAttribute(name, value);
    }

    /**
     * Returns the forms found in the page in the order in which they appear.
     *
     * @throws SAXException
     *             thrown if there is an error parsing the response.
     **/
    @Override
    public WebForm[] getForms() throws SAXException {
        return getReceivedPage().getForms();
    }

    /**
     * Returns the form found in the page with the specified name.
     *
     * @throws SAXException
     *             thrown if there is an error parsing the response.
     **/
    @Override
    public WebForm getFormWithName(String name) throws SAXException {
        return getReceivedPage().getFormWithName(name);
    }

    /**
     * Returns the form found in the page with the specified ID.
     *
     * @throws SAXException
     *             thrown if there is an error parsing the response.
     **/
    @Override
    public WebForm getFormWithID(String ID) throws SAXException {
        return getReceivedPage().getFormWithID(ID);
    }

    /**
     * Returns the first form found in the page matching the specified criteria.
     *
     * @throws SAXException
     *             thrown if there is an error parsing the response.
     **/
    @Override
    public WebForm getFirstMatchingForm(HTMLElementPredicate predicate, Object criteria) throws SAXException {
        return getReceivedPage().getFirstMatchingForm(predicate, criteria);
    }

    /**
     * Returns all forms found in the page matching the specified criteria.
     *
     * @throws SAXException
     *             thrown if there is an error parsing the response.
     **/
    @Override
    public WebForm[] getMatchingForms(HTMLElementPredicate predicate, Object criteria) throws SAXException {
        return getReceivedPage().getMatchingForms(predicate, criteria);
    }

    /**
     * Returns the links found in the page in the order in which they appear.
     *
     * @throws SAXException
     *             thrown if there is an error parsing the response.
     **/
    @Override
    public WebLink[] getLinks() throws SAXException {
        return getReceivedPage().getLinks();
    }

    /**
     * Returns the first link which contains the specified text.
     *
     * @throws SAXException
     *             thrown if there is an error parsing the response.
     **/
    @Override
    public WebLink getLinkWith(String text) throws SAXException {
        return getReceivedPage().getLinkWith(text);
    }

    /**
     * Returns the first link which contains an image with the specified text as its 'alt' attribute.
     *
     * @throws SAXException
     *             thrown if there is an error parsing the response.
     **/
    @Override
    public WebLink getLinkWithImageText(String text) throws SAXException {
        return getReceivedPage().getLinkWithImageText(text);
    }

    /**
     * Returns the link found in the page with the specified name.
     *
     * @param name
     *            the name
     *
     * @return the link with name
     *
     * @throws SAXException
     *             thrown if there is an error parsing the response.
     */
    public WebLink getLinkWithName(String name) throws SAXException {
        return getReceivedPage().getLinkWithName(name);
    }

    /**
     * Returns the link found in the page with the specified ID.
     *
     * @param ID
     *            the id
     *
     * @return the link with ID
     *
     * @throws SAXException
     *             thrown if there is an error parsing the response.
     */
    public WebLink getLinkWithID(String ID) throws SAXException {
        return getReceivedPage().getLinkWithID(ID);
    }

    /**
     * Returns the first link found in the page matching the specified criteria.
     *
     * @throws SAXException
     *             thrown if there is an error parsing the response.
     **/
    @Override
    public WebLink getFirstMatchingLink(HTMLElementPredicate predicate, Object criteria) throws SAXException {
        return getReceivedPage().getFirstMatchingLink(predicate, criteria);
    }

    /**
     * Returns all links found in the page matching the specified criteria.
     *
     * @throws SAXException
     *             thrown if there is an error parsing the response.
     **/
    @Override
    public WebLink[] getMatchingLinks(HTMLElementPredicate predicate, Object criteria) throws SAXException {
        return getReceivedPage().getMatchingLinks(predicate, criteria);
    }

    /**
     * Returns the images found in the page in the order in which they appear.
     *
     * @throws SAXException
     *             thrown if there is an error parsing the response.
     **/
    @Override
    public WebImage[] getImages() throws SAXException {
        return getReceivedPage().getImages();
    }

    /**
     * Returns the image found in the page with the specified name attribute.
     *
     * @throws SAXException
     *             thrown if there is an error parsing the response.
     **/
    @Override
    public WebImage getImageWithName(String source) throws SAXException {
        return getReceivedPage().getImageWithName(source);
    }

    /**
     * Returns the first image found in the page with the specified src attribute.
     *
     * @throws SAXException
     *             thrown if there is an error parsing the response.
     **/
    @Override
    public WebImage getImageWithSource(String source) throws SAXException {
        return getReceivedPage().getImageWithSource(source);
    }

    /**
     * Returns the first image found in the page with the specified alt attribute.
     **/
    @Override
    public WebImage getImageWithAltText(String altText) throws SAXException {
        return getReceivedPage().getImageWithAltText(altText);
    }

    /**
     * Returns an array of text blocks found in the page.
     */
    @Override
    public TextBlock[] getTextBlocks() throws SAXException {
        return getReceivedPage().getTextBlocks();
    }

    /**
     * Returns the text block after the specified block, if any.
     *
     * @param block
     *            the block
     *
     * @return the next text block
     *
     * @throws SAXException
     *             the SAX exception
     */
    public TextBlock getNextTextBlock(TextBlock block) throws SAXException {
        return getReceivedPage().getNextTextBlock(block);
    }

    /**
     * Returns the first link found in the page matching the specified criteria.
     *
     * @param predicate
     *            the predicate
     * @param criteria
     *            the criteria
     *
     * @return the first matching text block
     *
     * @throws SAXException
     *             thrown if there is an error parsing the response.
     */
    public TextBlock getFirstMatchingTextBlock(HTMLElementPredicate predicate, Object criteria) throws SAXException {
        return getReceivedPage().getFirstMatchingTextBlock(predicate, criteria);
    }

    /**
     * Returns a copy of the domain object model tree associated with this response. If the response is HTML, it will
     * use a special parser which can transform HTML into an XML DOM.
     *
     * @return the dom
     *
     * @throws SAXException
     *             thrown if there is an error parsing the response.
     */
    public Document getDOM() throws SAXException {
        if (isHTML()) {
            return (Document) getReceivedPage().getDOM();
        }
        try {
            return HttpUnitUtils.parse(new InputSource(new StringReader(getText())));
        } catch (IOException | URISyntaxException e) {
            throw new SAXException(e);
        }
    }

    /**
     * Returns the top-level tables found in this page in the order in which they appear.
     *
     * @throws SAXException
     *             thrown if there is an error parsing the response.
     **/
    @Override
    public WebTable[] getTables() throws SAXException {
        return getReceivedPage().getTables();
    }

    /**
     * Returns the first table in the response which matches the specified predicate and value. Will recurse into any
     * nested tables, as needed.
     *
     * @return the selected table, or null if none is found
     **/
    @Override
    public WebTable getFirstMatchingTable(HTMLElementPredicate predicate, Object criteria) throws SAXException {
        return getReceivedPage().getFirstMatchingTable(predicate, criteria);
    }

    /**
     * Returns all tables found in the page matching the specified criteria.
     *
     * @throws SAXException
     *             thrown if there is an error parsing the response.
     **/
    @Override
    public WebTable[] getMatchingTables(HTMLElementPredicate predicate, Object criteria) throws SAXException {
        return getReceivedPage().getMatchingTables(predicate, criteria);
    }

    /**
     * Returns the first table in the response which has the specified text as the full text of its first non-blank row
     * and non-blank column. Will recurse into any nested tables, as needed. Case is ignored.
     *
     * @throws SAXException
     *             thrown if there is an error parsing the response.
     *
     * @return the selected table, or null if none is found
     **/
    @Override
    public WebTable getTableStartingWith(String text) throws SAXException {
        return getReceivedPage().getTableStartingWith(text);
    }

    /**
     * Returns the first table in the response which has the specified text as a prefix of the text of its first
     * non-blank row and non-blank column. Will recurse into any nested tables, as needed. Case is ignored.
     *
     * @throws SAXException
     *             thrown if there is an error parsing the response.
     *
     * @return the selected table, or null if none is found
     **/
    @Override
    public WebTable getTableStartingWithPrefix(String text) throws SAXException {
        return getReceivedPage().getTableStartingWithPrefix(text);
    }

    /**
     * Returns the first table in the response which has the specified text as its summary attribute. Will recurse into
     * any nested tables, as needed. Case is ignored.
     *
     * @throws SAXException
     *             thrown if there is an error parsing the response.
     *
     * @return the selected table, or null if none is found
     **/
    @Override
    public WebTable getTableWithSummary(String text) throws SAXException {
        return getReceivedPage().getTableWithSummary(text);
    }

    /**
     * Returns the first table in the response which has the specified text as its ID attribute. Will recurse into any
     * nested tables, as needed. Case is ignored.
     *
     * @throws SAXException
     *             thrown if there is an error parsing the response.
     *
     * @return the selected table, or null if none is found
     **/
    @Override
    public WebTable getTableWithID(String text) throws SAXException {
        return getReceivedPage().getTableWithID(text);
    }

    // ---------------------------------------- JavaScript methods ----------------------------------------

    /**
     * get the scriptable object for this WebResponse.
     *
     * @return the scriptable object
     */
    public Scriptable getScriptableObject() {
        ScriptingHandler result = this.getScriptingHandler();
        if (!(result instanceof Scriptable)) {
            throw new RuntimeException(
                    "getScriptableObject failed for " + result.getClass().getName() + " - not a Scriptable");
        }
        return (Scriptable) result;
    }

    /**
     * Sets the scripting handler.
     *
     * @param scriptingHandler
     *            the new scripting handler
     */
    public void setScriptingHandler(ScriptingHandler scriptingHandler) {
        _scriptingHandler = scriptingHandler;
    }

    @Override
    public ScriptingHandler getScriptingHandler() {
        if (_scriptingHandler == null) {
            _scriptingHandler = HttpUnitOptions.getScriptingEngine().createHandler(this);
        }
        return _scriptingHandler;
    }

    /**
     * Creates the javascript scripting handler.
     *
     * @return the scripting handler
     */
    public ScriptingHandler createJavascriptScriptingHandler() {
        return new Scriptable();
    }

    /**
     * create a DOMScriptingHandler.
     *
     * @return the DOM scripting handler (the window)
     */
    public ScriptingHandler createDomScriptingHandler() {
        if (!isHTML()) {
            return new DomWindow(this);
        }
        try {
            HTMLPage page = this.getReceivedPage();
            Node rootNode = page.getRootNode();
            HTMLDocumentImpl document = (HTMLDocumentImpl) rootNode;
            DomWindow result = document.getWindow();
            result.setProxy(this);
            return result;
        } catch (SAXException e) {
            return new DomWindow(this);
        }
    }

    /**
     * New delegate.
     *
     * @param delegateClassName
     *            the delegate class name
     *
     * @return the scriptable delegate
     */
    public static ScriptableDelegate newDelegate(String delegateClassName) {
        if (delegateClassName.equalsIgnoreCase("Option")) {
            return FormControl.newSelectionOption();
        }
        throw new IllegalArgumentException("No such scripting class supported: " + delegateClassName);
    }

    /**
     * Gets the document scriptable.
     *
     * @return the document scriptable
     */
    HTMLPage.Scriptable getDocumentScriptable() {
        return getScriptableObject().getDocument();
    }

    /**
     * open a a new Window with the given name and relative URL.
     *
     * @param name
     *            - the name of the window
     * @param relativeUrl
     *            - the relative URL to be used
     *
     * @return the WebResponse as a DomWindowProxy
     *
     * @throws IOException
     *             Signals that an I/O exception has occurred.
     * @throws SAXException
     *             the SAX exception
     * @throws URISyntaxException
     *             the URI syntax exception
     */
    @Override
    public DomWindowProxy openNewWindow(String name, String relativeUrl)
            throws IOException, SAXException, URISyntaxException {
        if (relativeUrl == null || relativeUrl.trim().isEmpty()) {
            relativeUrl = "about:";
        }
        GetMethodWebRequest request = new GetMethodWebRequest(getURL(), relativeUrl, _frame, name);
        return _window.getResponse(request);
    }

    @Override
    public DomWindowProxy submitRequest(HTMLElementImpl sourceElement, String method, String location, String target,
            MessageBody requestBody) throws IOException, SAXException, URISyntaxException {
        if (method.equalsIgnoreCase("get")) {
            return getWindow().sendRequest(new GetMethodWebRequest(this, sourceElement, getURL(), location, target));
        }
        return null;
    }

    @Override
    public void close() {
        if (getFrameName().equals(WebRequest.TOP_FRAME)) {
            _window.close();
        }
    }

    @Override
    public void alert(String message) {
        _client.postAlert(message);
    }

    @Override
    public boolean confirm(String message) {
        return _client.getConfirmationResponse(message);
    }

    @Override
    public String prompt(String prompt, String defaultResponse) {
        return _client.getUserResponse(prompt, defaultResponse);
    }

    /**
     * Gets the base target.
     *
     * @return the base target
     */
    String getBaseTarget() {
        return _baseTarget;
    }

    /**
     * The Class Scriptable.
     */
    public class Scriptable extends ScriptableDelegate implements NamedDelegate {

        /**
         * Instantiates a new scriptable.
         */
        public Scriptable() {
        }

        /**
         * Alert user.
         *
         * @param message
         *            the message
         */
        public void alertUser(String message) {
            alert(message);
        }

        /**
         * Gets the confirmation response.
         *
         * @param message
         *            the message
         *
         * @return the confirmation response
         */
        public boolean getConfirmationResponse(String message) {
            return confirm(message);
        }

        /**
         * Gets the user response.
         *
         * @param prompt
         *            the prompt
         * @param defaultResponse
         *            the default response
         *
         * @return the user response
         */
        public String getUserResponse(String prompt, String defaultResponse) {
            return prompt(prompt, defaultResponse);
        }

        /**
         * Gets the client properties.
         *
         * @return the client properties
         */
        public ClientProperties getClientProperties() {
            return _client == null ? ClientProperties.getDefaultProperties() : _client.getClientProperties();
        }

        /**
         * Gets the document.
         *
         * @return the document
         */
        public HTMLPage.Scriptable getDocument() {
            try {
                if (!isHTML()) {
                    replaceText(BLANK_HTML, HTML_CONTENT);
                }
                return getReceivedPage().getScriptableObject();
            } catch (SAXException e) {
                throw new RuntimeException(e.toString());
            }
        }

        /**
         * Gets the frames.
         *
         * @return the frames
         *
         * @throws SAXException
         *             the SAX exception
         */
        public Scriptable[] getFrames() throws SAXException {
            String[] names = getFrameNames();
            Scriptable[] frames = new Scriptable[names.length];
            for (int i = 0; i < frames.length; i++) {
                frames[i] = getSubframeContents(names[i]).getScriptableObject();
            }
            return frames;
        }

        /**
         * Load.
         *
         * @throws SAXException
         *             the SAX exception
         */
        public void load() throws SAXException {
            if (isHTML() && isWithParse()) {
                getReceivedPage().getForms(); // TODO be more explicit here - don't care about forms, after all
                doEventScript(getReceivedPage().getOnLoadEvent());
            }
        }

        /**
         * Open.
         *
         * @param urlString
         *            the url string
         * @param name
         *            the name
         * @param features
         *            the features
         * @param replace
         *            the replace
         *
         * @return the scriptable
         *
         * @throws IOException
         *             Signals that an I/O exception has occurred.
         * @throws SAXException
         *             the SAX exception
         * @throws URISyntaxException
         *             the URI syntax exception
         */
        public Scriptable open(String urlString, String name, String features, boolean replace)
                throws IOException, SAXException, URISyntaxException {
            WebResponse response = (WebResponse) openNewWindow(name, urlString);
            return response == null ? null : response.getScriptableObject();
        }

        /**
         * Close window.
         */
        public void closeWindow() {
            close();
        }

        /**
         * Returns the value of the named property. Will return null if the property does not exist.
         **/
        @Override
        public Object get(String propertyName) {
            if (propertyName.equals("name")) {
                return getName();
            }
            if (propertyName.equalsIgnoreCase("top")) {
                return _window.getFrameContents(WebRequest.TOP_FRAME).getScriptableObject();
            }
            if (propertyName.equalsIgnoreCase("parent")) {
                return _window.getParentFrameContents(_frame).getScriptableObject();
            }
            if (propertyName.equalsIgnoreCase("opener")) {
                return getFrameName().equals(WebRequest.TOP_FRAME) ? getScriptable(_window.getOpener()) : null;
            }
            if (propertyName.equalsIgnoreCase("closed")) {
                return getFrameName().equals(WebRequest.TOP_FRAME) && _window.isClosed() ? Boolean.TRUE : Boolean.FALSE;
            }
            try {
                return getSubframeContents(propertyName).getScriptableObject();
            } catch (NoSuchFrameException e) {
                return super.get(propertyName);
            }
        }

        @Override
        public String getName() {
            String windowName = getFrameName().equals(WebRequest.TOP_FRAME) ? _window.getName() : getFrameName();
            return windowName.startsWith(WebWindow.NO_NAME) ? "" : windowName;
        }

        /**
         * Gets the scriptable.
         *
         * @param opener
         *            the opener
         *
         * @return the scriptable
         */
        private Scriptable getScriptable(WebResponse opener) {
            return opener == null ? null : opener.getScriptableObject();
        }

        /**
         * Sets the value of the named property. Will throw a runtime exception if the property does not exist or cannot
         * accept the specified value.
         **/
        @Override
        public void set(String propertyName, Object value) {
            if (propertyName.equals("name")) {
                if (value == null) {
                    value = "";
                }
                if (getFrameName().equals(WebRequest.TOP_FRAME)) {
                    _window.setName(value.toString());
                }
            } else {
                super.set(propertyName, value);
            }
        }

        /**
         * Sets the location.
         *
         * @param relativeURL
         *            the new location
         *
         * @throws IOException
         *             Signals that an I/O exception has occurred.
         * @throws SAXException
         *             the SAX exception
         * @throws URISyntaxException
         *             the URI syntax exception
         */
        public void setLocation(String relativeURL) throws IOException, SAXException, URISyntaxException {
            getWindow().getResponse(new GetMethodWebRequest(_pageURL, relativeURL, _frame.getName()));
        }

        /**
         * Gets the url.
         *
         * @return the url
         */
        public URL getURL() {
            return WebResponse.this._pageURL;
        }
    }

    // ---------------------------------------- Object methods --------------------------------------------

    @Override
    public abstract String toString();

    // ----------------------------------------- protected members -----------------------------------------------

    /**
     * Constructs a response object. see [ 1159858 ] patch for RFE 1159844 (parsing intercepted pages)
     *
     * @param client
     *            the client
     * @param frame
     *            the frame to hold the response
     * @param url
     *            the url from which the response was received
     */
    protected WebResponse(WebClient client, FrameSelector frame, URL url) {
        _client = client;
        _baseURL = _pageURL = url;
        _baseTarget = frame.getName();
        _frame = frame;
        // intialize window for interception as described in
        // https://sourceforge.net/tracker/index.php?func=detail&aid=1159844&group_id=6550&atid=356550
        if (client != null) {
            _window = client.getMainWindow();
        }
    }

    /**
     * Constructs a response object.
     *
     * @param client
     *            the client
     * @param frame
     *            the frame to hold the response
     * @param url
     *            the url from which the response was received
     * @param text
     *            the text
     */
    protected WebResponse(WebClient client, FrameSelector frame, URL url, String text) {
        this(client, frame, url);
        _responseText = text;
    }

    /**
     * Define raw input stream.
     *
     * @param inputStream
     *            the input stream
     *
     * @throws IOException
     *             Signals that an I/O exception has occurred.
     */
    protected final void defineRawInputStream(InputStream inputStream) throws IOException {
        if (_inputStream != null || _responseText != null) {
            throw new IllegalStateException("Must be called before response text is defined.");
        }

        // please note bug report [ 1119205 ] EOFExceptions while using a Proxy
        // and patch proposal below
        // by Ralf Bust
        /*
         * original 1.6.2 code if (encodedUsingGZIP()) { byte[] compressedData = readFromStream( inputStream,
         * getContentLength() ); _inputStream = new GZIPInputStream( new ByteArrayInputStream( compressedData ) ); }
         * else { _inputStream = inputStream; }
         */

        if (encodedUsingGZIP()) {
            try {
                _inputStream = new GZIPInputStream(inputStream);
            } catch (EOFException eof) {
                _inputStream = inputStream;
            }
        } else {
            _inputStream = inputStream;
        }
    }

    /**
     * Encoded using GZIP.
     *
     * @return true, if successful
     */
    private boolean encodedUsingGZIP() {
        String encoding = getHeaderField("Content-Encoding");
        return encoding != null && encoding.indexOf("gzip") >= 0;
    }

    /**
     * Overwrites the current value (if any) of the content type header.
     *
     * @param value
     *            the new content type header
     */
    protected void setContentTypeHeader(String value) {
        _contentHeader = value;
    }

    // ------------------------------------------ package members ------------------------------------------------

    /** The Constant BLANK_HTML. */
    static final String BLANK_HTML = "";

    /**
     * Creates the blank response.
     *
     * @return the web response
     */
    static WebResponse createBlankResponse() {
        return new DefaultWebResponse(BLANK_HTML);
    }

    /**
     * Gets the window.
     *
     * @return the window
     */
    WebWindow getWindow() {
        return _window;
    }

    /**
     * Sets the window.
     *
     * @param window
     *            the new window
     */
    void setWindow(WebWindow window) {
        _window = window;
    }

    /**
     * replace the given text
     *
     * @param text
     *            - the text to replace
     * @param contentType
     *            - the contenttype
     */
    @Override
    public boolean replaceText(String text, String contentType) {
        if (_parsingPage) {
            return false;
        }
        _responseText = text;
        _inputStream = null;
        _page = null;
        _contentType = contentType;
        _baseURL = null;
        _baseTarget = _frame.getName();
        _refreshHeader = null;

        try {
            readTags(text.getBytes(StandardCharsets.UTF_8));
        } catch (MalformedURLException | URISyntaxException e) {
            throw new RuntimeException("Failure while attempting to reparse text: " + e);
        }
        return true;
    }

    /**
     * Returns the frames found in the page in the order in which they appear.
     *
     * @return the frame requests
     *
     * @throws SAXException
     *             the SAX exception
     */
    WebRequest[] getFrameRequests() throws SAXException {
        WebFrame[] frames = getFrames();
        List<WebRequest> requests = new ArrayList<>();
        for (WebFrame frame : frames) {
            if (frame.hasInitialRequest()) {
                requests.add(frame.getInitialRequest());
            }
        }

        return requests.toArray(new WebRequest[requests.size()]);
    }

    // --------------------------------- private members --------------------------------------

    /** The window. */
    private WebWindow _window;

    /** The page. */
    private HTMLPage _page;

    /** The content header. */
    private String _contentHeader;

    /** The content length. */
    private int _contentLength = UNINITIALIZED_INT;

    /** The content type. */
    private String _contentType;

    /** The character set. */
    private String _characterSet;

    /** The refresh request. */
    private WebRequest _refreshRequest;

    /** The refresh delay. */
    private int _refreshDelay = -1; // initialized to invalid value

    /** the response as a String. */
    private String _responseText;

    /** the response as a byte array. */
    private byte[] _bytes;

    /** The input stream. */
    private InputStream _inputStream;

    /** The page URL. */
    private final URL _pageURL;

    /** The client. */
    private final WebClient _client;

    /**
     * getter for the WebClient.
     *
     * @return the web client for this WebResponse (if any)
     */
    public WebClient getClient() {
        return _client;
    }

    /** The scripting handler. */
    private ScriptingHandler _scriptingHandler;

    /**
     * Load response text.
     *
     * @throws IOException
     *             Signals that an I/O exception has occurred.
     * @throws URISyntaxException
     *             the URI syntax exception
     */
    protected void loadResponseText() throws IOException, URISyntaxException {
        if (_responseText != null) {
            throw new IllegalStateException("May only invoke loadResponseText once");
        }
        _responseText = "";

        try (InputStream inputStream = getInputStream()) {
            final int contentLength = this.encodedUsingGZIP() ? -1 : getContentLength();
            int bytesRemaining = contentLength < 0 ? Integer.MAX_VALUE : contentLength;
            _bytes = readFromStream(inputStream, bytesRemaining);

            readTags(_bytes);
            _responseText = new String(_bytes, Charset.forName(getCharacterSet()));
            _inputStream = new ByteArrayInputStream(_bytes);

            if (HttpUnitOptions.isCheckContentLength() && contentLength >= 0 && _bytes.length != contentLength) {
                throw new IOException(
                        "Truncated message. Expected length: " + contentLength + ", Actual length: " + _bytes.length);
            }
        }
    }

    /**
     * Read from stream.
     *
     * @param inputStream
     *            the input stream
     * @param maxBytes
     *            the max bytes
     *
     * @return the byte[]
     *
     * @throws IOException
     *             Signals that an I/O exception has occurred.
     */
    private byte[] readFromStream(InputStream inputStream, int maxBytes) throws IOException {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        byte[] buffer = new byte[8 * 1024];
        int count = 0;
        if (maxBytes > 0) {
            do {
                outputStream.write(buffer, 0, count);
                maxBytes -= count;
                if (maxBytes <= 0) {
                    break;
                }
                count = inputStream.read(buffer, 0, Math.min(maxBytes, buffer.length));
            } while (count != -1);
        } else {
            do {
                outputStream.write(buffer, 0, count);
                int available = getAvailableBytes(inputStream);
                count = available == 0 ? -1 : inputStream.read(buffer, 0, buffer.length);
            } while (count != -1);
        }

        return outputStream.toByteArray();
    }

    /**
     * Gets the available bytes.
     *
     * @param inputStream
     *            the input stream
     *
     * @return the available bytes
     *
     * @throws IOException
     *             Signals that an I/O exception has occurred.
     */
    private int getAvailableBytes(InputStream inputStream) throws IOException {
        int timeLeft = UNKNOWN_LENGTH_TIMEOUT;
        int available;
        do {
            timeLeft -= UNKNOWN_LENGTH_RETRY_INTERVAL;
            try {
                Thread.sleep(UNKNOWN_LENGTH_RETRY_INTERVAL);
            } catch (InterruptedException e) {
                Thread.interrupted();
                /* do nothing */
            }
            available = inputStream.available();
        } while (available == 0 && timeLeft > 0);
        return available;
    }

    /**
     * read the tags from the given message.
     *
     * @param rawMessage
     *            the raw message
     *
     * @throws MalformedURLException
     *             the malformed URL exception
     * @throws URISyntaxException
     *             the URI syntax exception
     */
    private void readTags(byte[] rawMessage) throws MalformedURLException, URISyntaxException {
        ByteTagParser parser = new ByteTagParser(rawMessage);
        ByteTag tag = parser.getNextTag();
        while (tag != null) {
            if (tag.getName().equalsIgnoreCase("meta")) {
                processMetaTag(tag);
            }
            if (tag.getName().equalsIgnoreCase("base")) {
                processBaseTag(tag);
            }
            // loop over a noscript region
            if (tag.getName().equalsIgnoreCase("noscript") && HttpUnitOptions.isScriptingEnabled()) {
                do {
                    tag = parser.getNextTag();
                } while (!tag.getName().equalsIgnoreCase("/noscript"));
            }
            tag = parser.getNextTag();
        }
    }

    /**
     * Process base tag.
     *
     * @param tag
     *            the tag
     *
     * @throws MalformedURLException
     *             the malformed URL exception
     * @throws URISyntaxException
     *             the URI syntax exception
     */
    private void processBaseTag(ByteTag tag) throws MalformedURLException, URISyntaxException {
        if (tag.getAttribute("href") != null) {
            _baseURL = getURL() == null ? new URI(tag.getAttribute("href")).toURL()
                    : getURL().toURI().resolve(tag.getAttribute("href")).toURL();
        }
        if (tag.getAttribute("target") != null) {
            _baseTarget = tag.getAttribute("target");
        }
    }

    /**
     * process MetaTags based on the tag.
     *
     * @param tag
     *            the tag
     */
    private void processMetaTag(ByteTag tag) {
        if (isHttpEquivMetaTag(tag, "content-type")) {
            inferContentType(tag.getAttribute("content"));
        } else if (isHttpEquivMetaTag(tag, "refresh")) {
            inferRefreshHeader(tag.getAttribute("content"));
        }
    }

    /**
     * check whether the given tag is a http equiv meta tag.
     *
     * @param tag
     *            the tag
     * @param headerName
     *            the header name
     *
     * @return true, if is http equiv meta tag
     */
    private boolean isHttpEquivMetaTag(ByteTag tag, String headerName) {
        String equiv1 = tag.getAttribute("http_equiv");
        String equiv2 = tag.getAttribute("http-equiv");
        return headerName.equalsIgnoreCase(equiv1) || headerName.equalsIgnoreCase(equiv2);
    }

    /**
     * infer the refresh Header.
     *
     * @param refreshHeader
     *            the refresh header
     */
    private void inferRefreshHeader(String refreshHeader) {
        String originalHeader = getHeaderField("Refresh");
        // System.err.println("original='"+originalHeader+"'\nrefreshHeader='"+refreshHeader+"'");
        if (originalHeader == null) {
            _refreshHeader = refreshHeader;
        }
    }

    /**
     * read the Refresh Request.
     */
    private void readRefreshRequest() {
        if (_refreshDelay >= 0) {
            return;
        }
        _refreshDelay = 0;
        String refreshHeader = _refreshHeader != null ? _refreshHeader : getHeaderField("Refresh");
        if (refreshHeader == null) {
            return;
        }

        int semicolonIndex = refreshHeader.indexOf(';');
        if (semicolonIndex < 0) {
            interpretRefreshHeaderElement(refreshHeader, refreshHeader);
        } else {
            interpretRefreshHeaderElement(refreshHeader.substring(0, semicolonIndex), refreshHeader);
            interpretRefreshHeaderElement(refreshHeader.substring(semicolonIndex + 1), refreshHeader);
        }
        if (_refreshRequest == null) {
            _refreshRequest = new GetMethodWebRequest(_pageURL, _pageURL.toString(), _frame.getName());
        }
    }

    /**
     * Interpret refresh header element.
     *
     * @param token
     *            the token
     * @param refreshHeader
     *            the refresh header
     */
    private void interpretRefreshHeaderElement(String token, String refreshHeader) {
        if (token.isEmpty()) {
            return;
        }
        try {
            if (Character.isDigit(token.charAt(0))) {
                _refreshDelay = Integer.parseInt(token);
            } else {
                _refreshRequest = new GetMethodWebRequest(_pageURL, getRefreshURL(token), _frame.getName());
            }
        } catch (NumberFormatException e) {
            System.out.println("Unable to interpret refresh tag: \"" + refreshHeader + '"');
        }
    }

    /**
     * Gets the refresh URL.
     *
     * @param text
     *            the text
     *
     * @return the refresh URL
     */
    private String getRefreshURL(String text) {
        text = text.trim();
        if (!text.toUpperCase().startsWith("URL")) {
            return HttpUnitUtils.stripQuotes(text);
        }
        int splitIndex = text.indexOf('=');
        String value = text.substring(splitIndex + 1).trim();
        return HttpUnitUtils.replaceEntities(HttpUnitUtils.stripQuotes(value));
    }

    /**
     * Infer content type.
     *
     * @param contentTypeHeader
     *            the content type header
     */
    private void inferContentType(String contentTypeHeader) {
        String originalHeader = getHeaderField("Content-type");
        if (originalHeader == null || originalHeader.indexOf("charset") < 0) {
            setContentTypeHeader(contentTypeHeader);
        }
    }

    /**
     * Gets the cookie jar.
     *
     * @return the cookie jar
     */
    CookieJar getCookieJar() {
        if (_cookies == null) {
            _cookies = new CookieJar(this);
        }
        return _cookies;
    }

    /** The cookies. */
    private CookieJar _cookies;

    /**
     * Read content type header.
     */
    private void readContentTypeHeader() {
        String contentHeader = _contentHeader != null ? _contentHeader : getHeaderField("Content-type");
        if (contentHeader == null) {
            _contentType = HttpUnitOptions.getDefaultContentType();
            setCharacterSet(HttpUnitOptions.getDefaultCharacterSet());
            _contentHeader = _contentType + ";charset=" + _characterSet;
        } else {
            String[] parts = HttpUnitUtils.parseContentTypeHeader(contentHeader);
            if (null != _client && null != _client.getClientProperties().getOverrideContentType()) {
                _contentType = _client.getClientProperties().getOverrideContentType();
            } else {
                _contentType = parts[0];
            }
            if (parts[1] != null) {
                setCharacterSet(parts[1]);
            }
        }
    }

    /**
     * Gets the frames.
     *
     * @return the frames
     *
     * @throws SAXException
     *             the SAX exception
     */
    private WebFrame[] getFrames() throws SAXException {
        if (isWithParse()) {
            return getReceivedPage().getFrames();
        }
        return new WebFrame[0];
    }

    /**
     * get the received Page.
     *
     * @return the received page
     *
     * @throws SAXException
     *             the SAX exception
     */
    HTMLPage getReceivedPage() throws SAXException {
        if (_page == null) {
            try {
                _parsingPage = true;
                if (HttpUnitOptions.isCheckHtmlContentType() && !isHTML()) {
                    throw new NotHTMLException(getContentType());
                }
                _page = new HTMLPage(this, _frame, _baseURL, _baseTarget, getCharacterSet());
                if (_withParse) {
                    _page.parse(getText(), _pageURL);
                    if (_page == null) {
                        throw new IllegalStateException("replaceText called in the middle of getReceivedPage()");
                    }
                    ((HTMLDocumentImpl) _page.getRootNode()).getWindow().setProxy(this);
                }
            } catch (IOException | URISyntaxException e) {
                HttpUnitUtils.handleException(e);
                throw new RuntimeException(e.toString());
            } finally {
                _parsingPage = false;
            }
        }
        return _page;
    }

    /** The default encoding. */
    private static String _defaultEncoding;

    /** The Constant DEFAULT_ENCODING_CANDIDATES. */
    private static final String[] DEFAULT_ENCODING_CANDIDATES = { StandardCharsets.ISO_8859_1.name(),
            StandardCharsets.US_ASCII.name() };

    /**
     * Gets the default encoding.
     *
     * @return the default encoding
     */
    static String getDefaultEncoding() {
        if (_defaultEncoding == null) {
            for (String element : DEFAULT_ENCODING_CANDIDATES) {
                if (isSupportedCharacterSet(element)) {
                    return _defaultEncoding = element;
                }
            }
            _defaultEncoding = Charset.defaultCharset().displayName();
        }
        return _defaultEncoding;
    }

    /**
     * Sets the character set.
     *
     * @param characterSet
     *            the new character set
     */
    private void setCharacterSet(String characterSet) {
        if (characterSet == null) {
            return;
        }

        _characterSet = isSupportedCharacterSet(characterSet) ? characterSet : getDefaultEncoding();
    }

    /**
     * Checks if is supported character set.
     *
     * @param characterSet
     *            the character set
     *
     * @return true, if is supported character set
     */
    private static boolean isSupportedCharacterSet(String characterSet) {
        try {
            return "abcd".getBytes(Charset.forName(characterSet)).length > 0;
        } catch (UnsupportedCharsetException e) {
            return false;
        }
    }

    /**
     * Sets the cookie.
     *
     * @param name
     *            the name
     * @param value
     *            the value
     */
    void setCookie(String name, String value) {
        _client.putCookie(name, value);
    }

    /**
     * Gets the cookie header.
     *
     * @return the cookie header
     */
    String getCookieHeader() {
        return _client.getCookieJar().getCookieHeaderField(getURL());
    }

    /**
     * Gets the referer.
     *
     * @return the referer
     */
    String getReferer() {
        return null;
    }

    // =======================================================================================

    /**
     * The Class ByteTag.
     */
    static class ByteTag {

        /**
         * Instantiates a new byte tag.
         *
         * @param buffer
         *            the buffer
         * @param start
         *            the start
         * @param length
         *            the length
         */
        ByteTag(byte[] buffer, int start, int length) {
            _buffer = new String(buffer, start, length, Charset.forName(WebResponse.getDefaultEncoding()))
                    .toCharArray();
            _name = nextToken();

            String attribute = "";
            String token = nextToken();
            while (!token.isEmpty()) {
                if (token.equals("=") && !attribute.isEmpty()) {
                    getAttributes().put(attribute.toLowerCase(Locale.ENGLISH), nextToken());
                    attribute = "";
                } else {
                    if (!attribute.isEmpty()) {
                        getAttributes().put(attribute.toLowerCase(Locale.ENGLISH), "");
                    }
                    attribute = token;
                }
                token = nextToken();
            }
        }

        /**
         * Gets the name.
         *
         * @return the name
         */
        public String getName() {
            return _name;
        }

        /**
         * Gets the attribute.
         *
         * @param attributeName
         *            the attribute name
         *
         * @return the attribute
         */
        public String getAttribute(String attributeName) {
            return (String) getAttributes().get(attributeName);
        }

        @Override
        public String toString() {
            return "ByteTag[ name=" + _name + ";attributes = " + _attributes + ']';
        }

        /**
         * Gets the attributes.
         *
         * @return the attributes
         */
        private java.util.Map getAttributes() {
            if (_attributes == null) {
                _attributes = new java.util.HashMap<>();
            }
            return _attributes;
        }

        /** The name. */
        private String _name = "";

        /** The attributes. */
        private java.util.Map _attributes;

        /** The buffer. */
        private char[] _buffer;

        /** The end. */
        private int _end = -1;

        /**
         * Next token.
         *
         * @return the string
         */
        private String nextToken() {
            int start = _end + 1;
            while (start < _buffer.length && Character.isWhitespace(_buffer[start])) {
                start++;
            }
            if (start >= _buffer.length) {
                return "";
            }
            if (_buffer[start] == '"') {
                for (_end = start + 1; _end < _buffer.length && _buffer[_end] != '"'; _end++) {

                }
                return new String(_buffer, start + 1, _end - start - 1);
            }
            if (_buffer[start] == '\'') {
                for (_end = start + 1; _end < _buffer.length && _buffer[_end] != '\''; _end++) {

                }
                return new String(_buffer, start + 1, _end - start - 1);
            }
            if (_buffer[start] == '=') {
                _end = start;
                return "=";
            }
            for (_end = start + 1; _end < _buffer.length && _buffer[_end] != '='
                    && !Character.isWhitespace(_buffer[_end]); _end++) {

            }
            return new String(_buffer, start, _end-- - start);
        }
    }

    // =======================================================================================

    /**
     * The Class ByteTagParser.
     */
    static class ByteTagParser {

        /**
         * Instantiates a new byte tag parser.
         *
         * @param buffer
         *            the buffer
         */
        ByteTagParser(byte[] buffer) {
            _buffer = buffer;
        }

        /**
         * Gets the next tag.
         *
         * @return the next tag
         */
        ByteTag getNextTag() {
            ByteTag byteTag = null;
            do {
                int _start = _end + 1;
                while (_start < _buffer.length && _buffer[_start] != '<') {
                    _start++;
                }
                // proposed patch for bug report
                // [ 1376739 ] iframe tag not recognized if Javascript code contains '<'
                // by Nathan Jakubiak
                // uncommented since it doesn't seem to fix the test in WebFrameTest.java
                // if (_scriptDepth > 0 && _start+1 < _buffer.length &&
                // _buffer[ _start+1 ] != '/') {
                // _end = _start+1;
                // continue;
                // }
                for (_end = _start + 1; _end < _buffer.length && _buffer[_end] != '>'; _end++) {

                }
                if (_end >= _buffer.length || _end < _start) {
                    return null;
                }
                byteTag = new ByteTag(_buffer, _start + 1, _end - _start - 1);
                if (byteTag.getName().equalsIgnoreCase("script")) {
                    _scriptDepth++;
                    return byteTag;
                }
                if (byteTag.getName().equalsIgnoreCase("/script")) {
                    _scriptDepth--;
                }
            } while (_scriptDepth > 0);
            return byteTag;
        }

        /** The script depth. */
        private int _scriptDepth = 0;

        /** The end. */
        private int _end = -1;

        /** The buffer. */
        private byte[] _buffer;
    }

    /**
     * allow access to the valid content Types.
     *
     * @return the validContentTypes
     */
    public static String[] getValidContentTypes() {
        return validContentTypes;
    }

    /**
     * allow modification of the valid content Types use with care.
     *
     * @param validContentTypes
     *            the validContentTypes to set
     */
    protected static void setValidContentTypes(String[] validContentTypes) {
        WebResponse.validContentTypes = validContentTypes;
    }

}

// =======================================================================================

/**
 * The Class DefaultWebResponse.
 */
class DefaultWebResponse extends WebResponse {

    /**
     * Instantiates a new default web response.
     *
     * @param text
     *            the text
     */
    DefaultWebResponse(String text) {
        this(null, null, text);
    }

    /**
     * Instantiates a new default web response.
     *
     * @param client
     *            the client
     * @param url
     *            the url
     * @param text
     *            the text
     */
    DefaultWebResponse(WebClient client, URL url, String text) {
        this(client, FrameSelector.TOP_FRAME, url, text);
    }

    /**
     * Instantiates a new default web response.
     *
     * @param client
     *            the client
     * @param frame
     *            the frame
     * @param url
     *            the url
     * @param text
     *            the text
     */
    DefaultWebResponse(WebClient client, FrameSelector frame, URL url, String text) {
        super(client, frame, url, text);
    }

    /**
     * Returns the response code associated with this response.
     **/
    @Override
    public int getResponseCode() {
        return HttpURLConnection.HTTP_OK;
    }

    /**
     * Returns the response message associated with this response.
     **/
    @Override
    public String getResponseMessage() {
        return "OK";
    }

    @Override
    public String[] getHeaderFieldNames() {
        return new String[] { "Content-type" };
    }

    /**
     * Returns the value for the specified header field. If no such field is defined, will return null.
     **/
    @Override
    public String getHeaderField(String fieldName) {
        if (fieldName.equalsIgnoreCase("Content-type")) {
            return "text/html; charset=us-ascii";
        }
        return null;
    }

    @Override
    public String[] getHeaderFields(String fieldName) {
        String value = getHeaderField(fieldName);
        return value == null ? new String[0] : new String[] { value };
    }

    @Override
    public String toString() {
        try {
            return "DefaultWebResponse [" + getText() + "]";
        } catch (IOException | URISyntaxException e) { // should never happen
            return "DefaultWebResponse [???]";
        }
    }
}
