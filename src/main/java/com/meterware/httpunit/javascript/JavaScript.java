/*
 * SPDX-License-Identifier: MIT
 * See LICENSE file for details.
 *
 * Copyright 2000-2026 Russell Gold
 * Copyright 2021-2026 hazendaz
 */
package com.meterware.httpunit.javascript;

import com.meterware.httpunit.ClientProperties;
import com.meterware.httpunit.HTMLPage;
import com.meterware.httpunit.HttpUnitOptions;
import com.meterware.httpunit.HttpUnitUtils;
import com.meterware.httpunit.WebForm;
import com.meterware.httpunit.WebImage;
import com.meterware.httpunit.WebLink;
import com.meterware.httpunit.WebResponse;
import com.meterware.httpunit.javascript.events.EventException;
import com.meterware.httpunit.javascript.events.EventTarget;
import com.meterware.httpunit.scripting.DocumentElement;
import com.meterware.httpunit.scripting.FormScriptable;
import com.meterware.httpunit.scripting.IdentifiedDelegate;
import com.meterware.httpunit.scripting.Input;
import com.meterware.httpunit.scripting.NamedDelegate;
import com.meterware.httpunit.scripting.ScriptableDelegate;
import com.meterware.httpunit.scripting.ScriptingEngine;
import com.meterware.httpunit.scripting.ScriptingHandler;
import com.meterware.httpunit.scripting.SelectionOption;
import com.meterware.httpunit.scripting.SelectionOptions;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.net.URISyntaxException;
import java.net.URL;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.mozilla.javascript.Context;
import org.mozilla.javascript.EvaluatorException;
import org.mozilla.javascript.JavaScriptException;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.ScriptableObject;
import org.mozilla.javascript.Undefined;
import org.xml.sax.SAXException;

/**
 * This class is the Rhino-compatible implementation of the JavaScript DOM objects.
 **/
public class JavaScript {

    /** The throw exceptions on error. */
    private static boolean _throwExceptionsOnError = true;

    /**
     * Instantiates a new java script.
     */
    public JavaScript() {
    }

    /**
     * Checks if is throw exceptions on error.
     *
     * @return true, if is throw exceptions on error
     */
    public static boolean isThrowExceptionsOnError() {
        return _throwExceptionsOnError;
    }

    /**
     * Sets the throw exceptions on error.
     *
     * @param throwExceptionsOnError
     *            the new throw exceptions on error
     */
    public static void setThrowExceptionsOnError(boolean throwExceptionsOnError) {
        _throwExceptionsOnError = throwExceptionsOnError;
    }

    /**
     * Initiates JavaScript execution for the specified web response.
     *
     * @param response
     *            the response
     *
     * @throws IllegalAccessException
     *             the illegal access exception
     * @throws InstantiationException
     *             the instantiation exception
     * @throws InvocationTargetException
     *             the invocation target exception
     * @throws EvaluatorException
     *             the evaluator exception
     * @throws EvaluatorException
     *             the evaluator exception
     * @throws SAXException
     *             the SAX exception
     * @throws JavaScriptException
     *             the java script exception
     */
    public static void run(WebResponse response) throws IllegalAccessException, InstantiationException,
            InvocationTargetException, EvaluatorException, EvaluatorException, SAXException, JavaScriptException {
        Context context = Context.enter();
        // suggest bug fix for large java scripts see
        // bug report [ 1216567 ] Exception for large javascripts
        // by Grzegorz Lukasik
        // and

        context.setOptimizationLevel(HttpUnitOptions.getJavaScriptOptimizationLevel());
        Scriptable scope = context.initStandardObjects(null);
        initHTMLObjects(scope);

        Window w = (Window) context.newObject(scope, "Window");
        w.initialize(null, response.getScriptableObject());
    }

    /**
     * Runs the onload event for the specified web response.
     *
     * @param response
     *            the response
     *
     * @throws EvaluatorException
     *             the evaluator exception
     * @throws EvaluatorException
     *             the evaluator exception
     * @throws InstantiationException
     *             the instantiation exception
     * @throws IllegalAccessException
     *             the illegal access exception
     * @throws InvocationTargetException
     *             the invocation target exception
     * @throws JavaScriptException
     *             the java script exception
     * @throws SAXException
     *             the SAX exception
     */
    public static void load(WebResponse response) throws EvaluatorException, InstantiationException,
            IllegalAccessException, InvocationTargetException, JavaScriptException, SAXException, EvaluatorException {
        if (!(response.getScriptableObject().getScriptEngine() instanceof JavaScriptEngine)) {
            run(response);
        }
        response.getScriptableObject().load();
    }

    /**
     * Inits the HTML objects.
     *
     * @param scope
     *            the scope
     *
     * @throws IllegalAccessException
     *             the illegal access exception
     * @throws InstantiationException
     *             the instantiation exception
     * @throws InvocationTargetException
     *             the invocation target exception
     * @throws EvaluatorException
     *             the evaluator exception
     */
    private static void initHTMLObjects(Scriptable scope)
            throws IllegalAccessException, InstantiationException, InvocationTargetException, EvaluatorException {
        ScriptableObject.defineClass(scope, Window.class);
        ScriptableObject.defineClass(scope, Document.class);
        ScriptableObject.defineClass(scope, Style.class);
        ScriptableObject.defineClass(scope, Location.class);
        ScriptableObject.defineClass(scope, Navigator.class);
        ScriptableObject.defineClass(scope, Screen.class);
        ScriptableObject.defineClass(scope, Link.class);
        ScriptableObject.defineClass(scope, Form.class);
        ScriptableObject.defineClass(scope, Control.class);
        ScriptableObject.defineClass(scope, Link.class);
        ScriptableObject.defineClass(scope, Image.class);
        ScriptableObject.defineClass(scope, Options.class);
        ScriptableObject.defineClass(scope, Option.class);
        ScriptableObject.defineClass(scope, ElementArray.class);
        ScriptableObject.defineClass(scope, HTMLElement.class);
    }

    /**
     * abstract Engine for JavaScript.
     */
    abstract static class JavaScriptEngine extends ScriptingEngineImpl implements EventTarget {

        /** The Constant serialVersionUID. */
        private static final long serialVersionUID = 1L;

        /** The scriptable. */
        protected ScriptableDelegate _scriptable;

        /** The parent. */
        protected JavaScriptEngine _parent;

        /** The event listeners. */
        protected Map _eventListeners = new HashMap<>(); // Map<String,Set<EventListener>>

        /** The event capture listeners. */
        protected Map _eventCaptureListeners = new HashMap<>(); // Map<String,Set<EventListener>>

        /**
         * Instantiates a new java script engine.
         */
        JavaScriptEngine() {
        }

        /**
         * initialize JavaScript for the given ScriptEngine.
         *
         * @param parent
         *            the parent
         * @param scriptable
         *            the scriptable
         *
         * @throws SAXException
         *             the SAX exception
         * @throws JavaScriptException
         *             the java script exception
         * @throws EvaluatorException
         *             the evaluator exception
         */
        void initialize(JavaScriptEngine parent, ScriptableDelegate scriptable)
                throws SAXException, JavaScriptException, EvaluatorException {
            _scriptable = scriptable;
            _scriptable.setScriptEngine(this);
            _parent = parent;
            if (parent != null) {
                setParentScope(parent);
            }
        }

        /**
         * Gets the name.
         *
         * @return the name
         */
        String getName() {
            return _scriptable instanceof NamedDelegate ? ((NamedDelegate) _scriptable).getName() : "";
        }

        /**
         * Gets the id.
         *
         * @return the id
         */
        String getID() {
            return _scriptable instanceof IdentifiedDelegate ? ((IdentifiedDelegate) _scriptable).getID() : "";
        }

        /**
         * get the event Handler script for the event e.g. onchange, onmousedown, onclick, onmouseup execute the script
         * if it's assigned by calling doEvent for the script
         *
         * @param eventName
         *            the event name
         *
         * @return true, if successful
         */
        @Override
        public boolean handleEvent(String eventName) {
            return _scriptable.handleEvent(eventName);
        }

        @Override
        public boolean has(String propertyName, Scriptable scriptable) {
            return super.has(propertyName, scriptable) || _scriptable != null && _scriptable.get(propertyName) != null;
        }

        @Override
        public Object get(String propertyName, Scriptable scriptable) {
            Object result = super.get(propertyName, scriptable);
            if (result != NOT_FOUND) {
                return result;
            }
            if (_scriptable == null) {
                return NOT_FOUND;
            }

            return convertIfNeeded(_scriptable.get(propertyName));

        }

        @Override
        public Object get(int i, Scriptable scriptable) {
            Object result = super.get(i, scriptable);
            if (result != NOT_FOUND) {
                return result;
            }
            if (_scriptable == null) {
                return NOT_FOUND;
            }

            return convertIfNeeded(_scriptable.get(i));
        }

        /**
         * Convert if needed.
         *
         * @param property
         *            the property
         *
         * @return the object
         */
        private Object convertIfNeeded(final Object property) {
            if (property == null) {
                return NOT_FOUND;
            }

            if (property instanceof ScriptableDelegate[]) {
                return toScriptable((ScriptableDelegate[]) property);
            }
            if (!(property instanceof ScriptableDelegate)) {
                return property;
            }
            return toScriptable((ScriptableDelegate) property);
        }

        /**
         * To scriptable.
         *
         * @param list
         *            the list
         *
         * @return the object
         */
        private Object toScriptable(ScriptableDelegate[] list) {
            Object[] delegates = new Object[list.length];
            for (int i = 0; i < delegates.length; i++) {
                delegates[i] = toScriptable(list[i]);
            }
            return Context.getCurrentContext().newArray(this, delegates);
        }

        @Override
        public void put(String propertyName, Scriptable scriptable, Object value) {
            if (_scriptable == null || _scriptable.get(propertyName) == null) {
                super.put(propertyName, scriptable, value);
            } else {
                _scriptable.set(propertyName, value);
            }
        }

        @Override
        public String toString() {
            return (_scriptable == null ? "prototype " : "") + getClassName();
        }

        @Override
        public ScriptingEngine newScriptingEngine(ScriptableDelegate child) {
            try {
                return (ScriptingEngine) toScriptable(child);
            } catch (Exception e) {
                HttpUnitUtils.handleException(e);
                throw new RuntimeException(e.toString());
            }
        }

        @Override
        public void clearCaches() {
        }

        /**
         * To string if not undefined.
         *
         * @param object
         *            the object
         *
         * @return the string
         */
        protected static String toStringIfNotUndefined(Object object) {
            return object == null || Undefined.instance.equals(object) ? null : object.toString();
        }

        /**
         * Converts a scriptable delegate obtained from a subobject into the appropriate Rhino-compatible Scriptable.
         *
         * @param delegate
         *            the delegate
         *
         * @return the object
         */
        final Object toScriptable(ScriptableDelegate delegate) {
            if (delegate == null) {
                return NOT_FOUND;
            }
            if (delegate.getScriptEngine() instanceof Scriptable) {
                return delegate.getScriptEngine();
            }
            try {
                JavaScriptEngine element = (JavaScriptEngine) Context.getCurrentContext().newObject(this,
                        getScriptableClassName(delegate));
                element.initialize(this, delegate);
                return element;
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                throw new RhinoException(e);
            }
        }

        /**
         * get the classname of the given ScriptableDelegate.
         *
         * @param delegate
         *            - the object to get the class name for
         *
         * @return - the simple local class name for the delegate e.g. Window, Document, Form, Link, Image, Options,
         *         Option, Control, HTMLElement
         */
        private String getScriptableClassName(ScriptableDelegate delegate) {
            if (delegate instanceof WebResponse.Scriptable) {
                return "Window";
            }
            if (delegate instanceof HTMLPage.Scriptable) {
                return "Document";
            }
            if (delegate instanceof FormScriptable) {
                return "Form";
            }
            if (delegate instanceof WebLink.Scriptable) {
                return "Link";
            }
            if (delegate instanceof WebImage.Scriptable) {
                return "Image";
            }
            if (delegate instanceof SelectionOptions) {
                return "Options";
            }
            if (delegate instanceof SelectionOption) {
                return "Option";
            }
            if (delegate instanceof Input) {
                return "Control";
            }
            if (delegate instanceof DocumentElement) {
                return "HTMLElement";
            }

            throw new IllegalArgumentException("Unknown ScriptableDelegate class: " + delegate.getClass());
        }

        /**
         * To element array.
         *
         * @param scriptables
         *            the scriptables
         *
         * @return the element array
         */
        protected ElementArray toElementArray(ScriptingHandler[] scriptables) {
            JavaScriptEngine[] elements = new JavaScriptEngine[scriptables.length];
            for (int i = 0; i < elements.length; i++) {
                elements[i] = (JavaScriptEngine) toScriptable((ScriptableDelegate) scriptables[i]);
            }
            ElementArray result = ElementArray.newElementArray(this);
            result.initialize(elements);
            return result;
        }

        /**
         * {@inheritDoc}
         */
        @Override
        public void jsFunction_addEventListener(String type, Scriptable listener, boolean useCapture) {
            if (useCapture) {
                Set set = (Set) _eventCaptureListeners.get(type); // Set<Scriptable>
                if (set == null) {
                    set = new HashSet<>();
                    _eventCaptureListeners.put(type, set);
                }
                set.add(listener);
            } else {
                Set set = (Set) _eventListeners.get(type); // Set<Scriptable>
                if (set == null) {
                    set = new HashSet<>();
                    _eventListeners.put(type, set);
                }
                set.add(listener);
            }
            // System.out.println(getClassName()+".addEventListener("+type+")");
        }

        /**
         * {@inheritDoc}
         */
        @Override
        public boolean jsFunction_dispatchEvent(Scriptable evt) throws EventException {
            // TODO implement event dispatching & listener invocation
            // System.out.println(getClassName()+".dispatchEvent("+evt.get("type",evt)+")");
            return true;
        }

        /**
         * {@inheritDoc}
         */
        @Override
        public void jsFunction_removeEventListener(String type, Scriptable listener, boolean useCapture) {
            if (useCapture) {
                Set set = (Set) _eventCaptureListeners.get(type); // Set<EventListener>
                if (set != null) {
                    set.remove(listener);
                }
            } else {
                Set set = (Set) _eventListeners.get(type); // Set<EventListener>
                if (set != null) {
                    set.remove(listener);
                }
            }
            // System.out.println(getClassName()+".removeEventListener("+type+")");
        }
    }

    /**
     * Window functions.
     */
    static public class Window extends JavaScriptEngine {

        /** The Constant serialVersionUID. */
        private static final long serialVersionUID = 1L;

        /** The document. */
        private Document _document;

        /** The navigator. */
        private Navigator _navigator;

        /** The location. */
        private Location _location;

        /** The screen. */
        private Screen _screen;

        /** The frames. */
        private ElementArray _frames;

        /**
         * Instantiates a new window.
         */
        public Window() {
        }

        @Override
        public String getClassName() {
            return "Window";
        }

        /**
         * Js get window.
         *
         * @return the window
         */
        public Window jsGet_window() {
            return this;
        }

        /**
         * Js get self.
         *
         * @return the window
         */
        public Window jsGet_self() {
            return this;
        }

        /**
         * Js get document.
         *
         * @return the document
         */
        public Document jsGet_document() {
            if (_document == null) {
                _document = (Document) toScriptable(getDelegate().getDocument());
            }
            return _document;
        }

        /**
         * Js get frames.
         *
         * @return the scriptable
         *
         * @throws SAXException
         *             the SAX exception
         * @throws JavaScriptException
         *             the java script exception
         * @throws EvaluatorException
         *             the evaluator exception
         */
        public Scriptable jsGet_frames() throws SAXException, JavaScriptException, EvaluatorException {
            if (_frames == null) {
                WebResponse.Scriptable[] scriptables = getDelegate().getFrames();
                Window[] frames = new Window[scriptables.length];
                for (int i = 0; i < frames.length; i++) {
                    frames[i] = (Window) toScriptable(scriptables[i]);
                }
                _frames = (ElementArray) Context.getCurrentContext().newObject(this, "ElementArray");
                _frames.initialize(frames);
            }
            return _frames;
        }

        /**
         * Js get navigator.
         *
         * @return the navigator
         */
        public Navigator jsGet_navigator() {
            return _navigator;
        }

        /**
         * Js get screen.
         *
         * @return the screen
         */
        public Screen jsGet_screen() {
            return _screen;
        }

        /**
         * Js get location.
         *
         * @return the location
         */
        public Location jsGet_location() {
            return _location;
        }

        /**
         * Js set location.
         *
         * @param relativeURL
         *            the relative URL
         *
         * @throws IOException
         *             Signals that an I/O exception has occurred.
         * @throws SAXException
         *             the SAX exception
         * @throws URISyntaxException
         *             the URI syntax exception
         */
        public void jsSet_location(String relativeURL) throws IOException, SAXException, URISyntaxException {
            setLocation(relativeURL);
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
        void setLocation(String relativeURL) throws IOException, SAXException, URISyntaxException {
            getDelegate().setLocation(relativeURL);
        }

        /**
         * initialize JavaScript for the given ScriptEngine
         */
        @Override
        void initialize(JavaScriptEngine parent, ScriptableDelegate scriptable)
                throws JavaScriptException, EvaluatorException, SAXException {
            super.initialize(parent, scriptable);

            _location = (Location) Context.getCurrentContext().newObject(this, "Location");
            _location.initialize(this, ((WebResponse.Scriptable) scriptable).getURL());

            _navigator = (Navigator) Context.getCurrentContext().newObject(this, "Navigator");
            _navigator.setClientProperties(getDelegate().getClientProperties());

            _screen = (Screen) Context.getCurrentContext().newObject(this, "Screen");
            _screen.setClientProperties(getDelegate().getClientProperties());
        }

        /**
         * javascript alert handling.
         *
         * @param message
         *            - the alert message
         */
        public void jsFunction_alert(String message) {
            getDelegate().alertUser(message);
        }

        /**
         * javascript built in function "toLowerCase".
         *
         * @param s
         *            the s
         *
         * @return the string
         */
        public String jsFunction_toLowerCase(String s) {
            return s.toLowerCase(Locale.ENGLISH);
        }

        /**
         * Js function confirm.
         *
         * @param message
         *            the message
         *
         * @return true, if successful
         */
        public boolean jsFunction_confirm(String message) {
            return getDelegate().getConfirmationResponse(message);
        }

        /**
         * Js function prompt.
         *
         * @param message
         *            the message
         * @param defaultResponse
         *            the default response
         *
         * @return the string
         */
        public String jsFunction_prompt(String message, String defaultResponse) {
            return getDelegate().getUserResponse(message, defaultResponse);
        }

        /**
         * Js function move to.
         *
         * @param x
         *            the x
         * @param y
         *            the y
         */
        public void jsFunction_moveTo(int x, int y) {
        }

        /**
         * Js function scroll to.
         *
         * @param x
         *            the x
         * @param y
         *            the y
         */
        public void jsFunction_scrollTo(int x, int y) {
        }

        /**
         * Js function focus.
         */
        public void jsFunction_focus() {
        }

        /**
         * Js function set timeout.
         */
        public void jsFunction_setTimeout() {
        }

        /**
         * Js function close.
         */
        public void jsFunction_close() {
            getDelegate().closeWindow();
        }

        /**
         * Js function open.
         *
         * @param url
         *            the url
         * @param name
         *            the name
         * @param features
         *            the features
         * @param replace
         *            the replace
         *
         * @return the window
         *
         * @throws JavaScriptException
         *             the java script exception
         * @throws EvaluatorException
         *             the evaluator exception
         * @throws IOException
         *             Signals that an I/O exception has occurred.
         * @throws SAXException
         *             the SAX exception
         * @throws URISyntaxException
         *             the URI syntax exception
         */
        public Window jsFunction_open(Object url, String name, String features, boolean replace)
                throws JavaScriptException, EvaluatorException, IOException, SAXException, URISyntaxException {
            WebResponse.Scriptable delegate = getDelegate().open(toStringIfNotUndefined(url), name, features, replace);
            return delegate == null ? null : (Window) toScriptable(delegate);
        }

        /**
         * The global "event" object is not supported, so return null (instead of causing '"event" is not defined').
         *
         * @return the location
         */
        public Location jsGet_event() {
            return null;
        }

        @Override
        public void clearCaches() {
            if (_document != null) {
                _document.clearCaches();
            }
        }

        @Override
        protected String getDocumentWriteBuffer() {
            return jsGet_document().getWriteBuffer().toString();
        }

        @Override
        protected void discardDocumentWriteBuffer() {
            jsGet_document().clearWriteBuffer();
        }

        /**
         * Gets the delegate.
         *
         * @return the delegate
         */
        private WebResponse.Scriptable getDelegate() {
            return (WebResponse.Scriptable) _scriptable;
        }
    }

    /**
     * Document script handling.
     */
    static public class Document extends JavaScriptEngine {

        /** The Constant serialVersionUID. */
        private static final long serialVersionUID = 1L;

        /** The forms. */
        private ElementArray _forms;

        /** The links. */
        private ElementArray _links;

        /** The images. */
        private ElementArray _images;

        /** The write buffer. */
        private StringBuilder _writeBuffer;

        /** The mime type. */
        private String _mimeType;

        /**
         * Instantiates a new document.
         */
        public Document() {
        }

        @Override
        public String getClassName() {
            return "Document";
        }

        @Override
        public void clearCaches() {
            _forms = _links = _images = null;
        }

        /**
         * Js get title.
         *
         * @return the string
         *
         * @throws SAXException
         *             the SAX exception
         */
        public String jsGet_title() throws SAXException {
            return getDelegate().getTitle();
        }

        /**
         * Js get images.
         *
         * @return the scriptable
         *
         * @throws SAXException
         *             the SAX exception
         */
        public Scriptable jsGet_images() throws SAXException {
            if (_images == null) {
                _images = toElementArray(getDelegate().getImages());
            }
            return _images;
        }

        /**
         * Js get links.
         *
         * @return the scriptable
         *
         * @throws SAXException
         *             the SAX exception
         */
        public Scriptable jsGet_links() throws SAXException {
            if (_links == null) {
                _links = toElementArray(getDelegate().getLinks());
            }
            return _links;
        }

        /**
         * Js get forms.
         *
         * @return the scriptable
         *
         * @throws SAXException
         *             the SAX exception
         */
        public Scriptable jsGet_forms() throws SAXException {
            if (_forms == null) {
                _forms = toElementArray(getDelegate().getForms());
            }
            return _forms;
        }

        /**
         * Js function get element by id.
         *
         * @param id
         *            the id
         *
         * @return the object
         */
        public Object jsFunction_getElementById(String id) {
            ScriptableDelegate elementWithID = getDelegate().getElementWithID(id);
            return elementWithID == null ? null : toScriptable(elementWithID);
        }

        /**
         * Js function get elements by name.
         *
         * @param name
         *            the name
         *
         * @return the object
         */
        public Object jsFunction_getElementsByName(String name) {
            return toElementArray(getDelegate().getElementsByName(name));
        }

        /**
         * Js function get elements by tag name.
         *
         * @param name
         *            the name
         *
         * @return the object
         */
        public Object jsFunction_getElementsByTagName(String name) {
            return toElementArray(getDelegate().getElementsByTagName(name));
        }

        /**
         * Js get location.
         *
         * @return the object
         */
        public Object jsGet_location() {
            return _parent == null ? NOT_FOUND : getWindow().jsGet_location();
        }

        /**
         * Js set location.
         *
         * @param urlString
         *            the url string
         *
         * @throws IOException
         *             Signals that an I/O exception has occurred.
         * @throws SAXException
         *             the SAX exception
         * @throws URISyntaxException
         *             the URI syntax exception
         */
        public void jsSet_location(String urlString) throws IOException, SAXException, URISyntaxException {
            if (urlString.startsWith("color")) {
                return;
            }
            getWindow().setLocation(urlString);
        }

        /**
         * Js get cookie.
         *
         * @return the string
         */
        public String jsGet_cookie() {
            return getDelegate().getCookie();
        }

        /**
         * Js set cookie.
         *
         * @param cookieSpec
         *            the cookie spec
         */
        public void jsSet_cookie(String cookieSpec) {
            final int equalsIndex = cookieSpec.indexOf('=');
            if (equalsIndex < 0) {
                return;
            }
            int endIndex = cookieSpec.indexOf(";", equalsIndex);
            if (endIndex < 0) {
                endIndex = cookieSpec.length();
            }
            String name = cookieSpec.substring(0, equalsIndex);
            String value = cookieSpec.substring(equalsIndex + 1, endIndex);
            getDelegate().setCookie(name, value);
        }

        /**
         * Gets the window.
         *
         * @return the window
         */
        private Window getWindow() {
            return (Window) _parent;
        }

        /**
         * Js function open.
         *
         * @param mimeType
         *            the mime type
         */
        public void jsFunction_open(Object mimeType) {
            _mimeType = toStringIfNotUndefined(mimeType);
        }

        /**
         * Js function close.
         */
        public void jsFunction_close() {
            if (getDelegate().replaceText(getWriteBuffer().toString(), _mimeType == null ? "text/html" : _mimeType)) {
                getWriteBuffer().setLength(0);
            }
        }

        /**
         * Js function write.
         *
         * @param string
         *            the string
         */
        public void jsFunction_write(String string) {
            getWriteBuffer().append(string);
        }

        /**
         * Js function writeln.
         *
         * @param string
         *            the string
         */
        public void jsFunction_writeln(String string) {
            getWriteBuffer().append(string).append((char) 0x0D).append((char) 0x0A);
        }

        /**
         * Gets the write buffer.
         *
         * @return the write buffer
         */
        protected StringBuilder getWriteBuffer() {
            if (_writeBuffer == null) {
                _writeBuffer = new StringBuilder();
            }
            return _writeBuffer;
        }

        /**
         * Clear write buffer.
         */
        protected void clearWriteBuffer() {
            _writeBuffer = null;
        }

        /**
         * Gets the delegate.
         *
         * @return the delegate
         */
        private HTMLPage.Scriptable getDelegate() {
            return (HTMLPage.Scriptable) _scriptable;
        }

        @Override
        public void jsFunction_addEventListener(String type, Scriptable listener, boolean useCapture) {
            // TODO Auto-generated method stub

        }

        @Override
        public boolean jsFunction_dispatchEvent(Scriptable evt) throws EventException {
            // TODO Auto-generated method stub
            return false;
        }

        @Override
        public void jsFunction_removeEventListener(String type, Scriptable listener, boolean useCapture) {
            // TODO Auto-generated method stub

        }

    }

    /**
     * The Class Location.
     */
    static public class Location extends JavaScriptEngine {

        /** The Constant serialVersionUID. */
        private static final long serialVersionUID = 1L;

        /** The url. */
        private URL _url;

        /** The window. */
        private Window _window;

        /**
         * Instantiates a new location.
         */
        public Location() {
        }

        @Override
        public String getClassName() {
            return "Location";
        }

        /**
         * Initialize.
         *
         * @param window
         *            the window
         * @param url
         *            the url
         */
        void initialize(Window window, URL url) {
            _window = window;
            _url = url;
        }

        /**
         * Js function replace.
         *
         * @param urlString
         *            the url string
         *
         * @throws IOException
         *             Signals that an I/O exception has occurred.
         * @throws SAXException
         *             the SAX exception
         * @throws URISyntaxException
         *             the URI syntax exception
         */
        public void jsFunction_replace(String urlString) throws IOException, SAXException, URISyntaxException {
            _window.setLocation(urlString);
        }

        /**
         * Js get href.
         *
         * @return the string
         */
        public String jsGet_href() {
            return toString();
        }

        /**
         * Js set href.
         *
         * @param urlString
         *            the url string
         *
         * @throws SAXException
         *             the SAX exception
         * @throws IOException
         *             Signals that an I/O exception has occurred.
         * @throws URISyntaxException
         *             the URI syntax exception
         */
        public void jsSet_href(String urlString) throws SAXException, IOException, URISyntaxException {
            _window.setLocation(urlString);
        }

        /**
         * Js get protocol.
         *
         * @return the string
         */
        public String jsGet_protocol() {
            return _url.getProtocol() + ':';
        }

        /**
         * Js get host.
         *
         * @return the string
         */
        public String jsGet_host() {
            return _url.getHost() + ':' + _url.getPort();
        }

        /**
         * Js get hostname.
         *
         * @return the string
         */
        public String jsGet_hostname() {
            return _url.getHost();
        }

        /**
         * Js get port.
         *
         * @return the string
         */
        public String jsGet_port() {
            return String.valueOf(_url.getPort());
        }

        /**
         * Js get pathname.
         *
         * @return the string
         */
        public String jsGet_pathname() {
            return _url.getPath();
        }

        /**
         * Js set pathname.
         *
         * @param newPath
         *            the new path
         *
         * @throws SAXException
         *             the SAX exception
         * @throws IOException
         *             Signals that an I/O exception has occurred.
         * @throws URISyntaxException
         *             the URI syntax exception
         */
        public void jsSet_pathname(String newPath) throws SAXException, IOException, URISyntaxException {
            if (!newPath.startsWith("/")) {
                newPath = '/' + newPath;
            }
            URL newURL;
            try {
                newURL = _url.toURI().resolve(newPath).toURL();
            } catch (URISyntaxException e) {
                throw new IOException("Unable to resolve pathname", e);
            }
            _window.setLocation(newURL.toExternalForm());
        }

        /**
         * Js get search.
         *
         * @return the string
         */
        public String jsGet_search() {
            return '?' + _url.getQuery();
        }

        /**
         * Js set search.
         *
         * @param newSearch
         *            the new search
         *
         * @throws SAXException
         *             the SAX exception
         * @throws IOException
         *             Signals that an I/O exception has occurred.
         * @throws URISyntaxException
         *             the URI syntax exception
         */
        public void jsSet_search(String newSearch) throws SAXException, IOException, URISyntaxException {
            if (!newSearch.startsWith("?")) {
                newSearch = '?' + newSearch;
            }
            _window.setLocation(jsGet_protocol() + "//" + jsGet_host() + jsGet_pathname() + newSearch);
        }

        /**
         * Returns the default value of this scriptable object. In this case, it returns simply the URL as a string.
         * Note that this method is necessary, since Rhino will only call the toString method directly if there are no
         * Rhino methods defined (jsGet_*, jsFunction_*, etc.)
         */
        @Override
        public Object getDefaultValue(Class typeHint) {
            return _url.toExternalForm();
        }

        @Override
        public String toString() {
            return _url.toExternalForm();
        }

    }

    /**
     * The Class Style.
     */
    static public class Style extends JavaScriptEngine {

        /** The Constant serialVersionUID. */
        private static final long serialVersionUID = 1L;

        /** The display. */
        private String _display = "inline";

        /** The visibility. */
        private String _visibility = "visible";

        /**
         * Instantiates a new style.
         */
        public Style() {
        }

        @Override
        public String getClassName() {
            return "Style";
        }

        /**
         * Js get display.
         *
         * @return the string
         */
        public String jsGet_display() {
            return _display;
        }

        /**
         * Js set display.
         *
         * @param display
         *            the display
         */
        public void jsSet_display(String display) {
            _display = display;
        }

        /**
         * Js get visibility.
         *
         * @return the string
         */
        public String jsGet_visibility() {
            return _visibility;
        }

        /**
         * Js set visibility.
         *
         * @param visibility
         *            the visibility
         */
        public void jsSet_visibility(String visibility) {
            _visibility = visibility;
        }
    }

    /**
     * The Class Navigator.
     */
    static public class Navigator extends JavaScriptEngine {

        /** The Constant serialVersionUID. */
        private static final long serialVersionUID = 1L;

        /** The client properties. */
        private ClientProperties _clientProperties;

        /**
         * Instantiates a new navigator.
         */
        public Navigator() {
        }

        @Override
        public String getClassName() {
            return "Navigator";
        }

        /**
         * Sets the client properties.
         *
         * @param clientProperties
         *            the new client properties
         */
        void setClientProperties(ClientProperties clientProperties) {
            _clientProperties = clientProperties;
        }

        /**
         * Js get app name.
         *
         * @return the string
         */
        public String jsGet_appName() {
            return _clientProperties.getApplicationName();
        }

        /**
         * Js get app code name.
         *
         * @return the string
         */
        public String jsGet_appCodeName() {
            return _clientProperties.getApplicationCodeName();
        }

        /**
         * Js get app version.
         *
         * @return the string
         */
        public String jsGet_appVersion() {
            return _clientProperties.getApplicationVersion();
        }

        /**
         * Js get user agent.
         *
         * @return the string
         */
        public String jsGet_userAgent() {
            return _clientProperties.getUserAgent();
        }

        /**
         * Js get platform.
         *
         * @return the string
         */
        public String jsGet_platform() {
            return _clientProperties.getPlatform();
        }

        /**
         * Js get plugins.
         *
         * @return the object[]
         */
        public Object[] jsGet_plugins() {
            return new Object[0];
        }

        /**
         * Js function java enabled.
         *
         * @return true, if successful
         */
        public boolean jsFunction_javaEnabled() {
            return false; // no support is provided for applets at present
        }

    }

    /**
     * The Class Screen.
     */
    static public class Screen extends JavaScriptEngine {

        /** The Constant serialVersionUID. */
        private static final long serialVersionUID = 1L;

        /** The client properties. */
        private ClientProperties _clientProperties;

        /**
         * Instantiates a new screen.
         */
        public Screen() {
        }

        /**
         * Sets the client properties.
         *
         * @param clientProperties
         *            the new client properties
         */
        void setClientProperties(ClientProperties clientProperties) {
            _clientProperties = clientProperties;
        }

        @Override
        public String getClassName() {
            return "Screen";
        }

        /**
         * Js get avail width.
         *
         * @return the int
         */
        public int jsGet_availWidth() {
            return _clientProperties.getAvailableScreenWidth();
        }

        /**
         * Js get avail height.
         *
         * @return the int
         */
        public int jsGet_availHeight() {
            return _clientProperties.getAvailHeight();
        }

    }

    /**
     * The Class ElementArray.
     */
    static public class ElementArray extends ScriptableObject {

        /** The Constant serialVersionUID. */
        private static final long serialVersionUID = 1L;

        /** The contents. */
        private JavaScriptEngine[] _contents = new HTMLElement[0];

        /**
         * New element array.
         *
         * @param parent
         *            the parent
         *
         * @return the element array
         */
        static ElementArray newElementArray(Scriptable parent) {
            try {
                return (ElementArray) Context.getCurrentContext().newObject(parent, "ElementArray");
            } catch (EvaluatorException | JavaScriptException e) {
                throw new RhinoException(e);
            }
        }

        /**
         * Instantiates a new element array.
         */
        public ElementArray() {
        }

        /**
         * Initialize.
         *
         * @param contents
         *            the contents
         */
        void initialize(JavaScriptEngine[] contents) {
            _contents = contents;
        }

        /**
         * Js get length.
         *
         * @return the int
         */
        public int jsGet_length() {
            return _contents.length;
        }

        @Override
        public String getClassName() {
            return "ElementArray";
        }

        @Override
        public Object get(int i, Scriptable scriptable) {
            if (i >= 0 && i < _contents.length) {
                return _contents[i];
            }
            return super.get(i, scriptable);
        }

        @Override
        public Object get(String name, Scriptable scriptable) {
            for (JavaScriptEngine content : _contents) {
                if (name.equalsIgnoreCase(content.getID())) {
                    return content;
                }
            }
            for (JavaScriptEngine content : _contents) {
                if (name.equalsIgnoreCase(content.getName())) {
                    return content;
                }
            }
            return super.get(name, scriptable);
        }

        /**
         * Gets the contents.
         *
         * @return the contents
         */
        protected JavaScriptEngine[] getContents() {
            return _contents;
        }
    }

    /**
     * HTML Element support for JavaScript.
     */
    static public class HTMLElement extends JavaScriptEngine {

        /** The Constant serialVersionUID. */
        private static final long serialVersionUID = 1L;

        /** The style. */
        private Style _style;

        /** The document. */
        private Document _document;

        /**
         * Instantiates a new html element.
         */
        public HTMLElement() {
        }

        @Override
        public String getClassName() {
            return "HTMLElement";
        }

        /**
         * Js get document.
         *
         * @return the document
         */
        public Document jsGet_document() {
            return _document;
        }

        /**
         * Js get style.
         *
         * @return the style
         */
        public Style jsGet_style() {
            return _style;
        }

        /**
         * arbitrary attribute access.
         *
         * @param attributeName
         *            the attribute name
         *
         * @return the object
         */
        public Object jsFunction_getAttribute(String attributeName) {
            return _scriptable.get(attributeName);
        }

        @Override
        void initialize(JavaScriptEngine parent, ScriptableDelegate scriptable)
                throws JavaScriptException, EvaluatorException, SAXException {
            super.initialize(parent, scriptable);
            _document = (Document) parent;
            _style = (Style) Context.getCurrentContext().newObject(this, "Style");
        }

    }

    /**
     * The Class Image.
     */
    static public class Image extends HTMLElement {

        /** The Constant serialVersionUID. */
        private static final long serialVersionUID = 1L;

        /**
         * Instantiates a new image.
         */
        public Image() {
        }

        @Override
        public String getClassName() {
            return "Image";
        }
    }

    /**
     * The Class Link.
     */
    static public class Link extends HTMLElement {

        /** The Constant serialVersionUID. */
        private static final long serialVersionUID = 1L;

        /**
         * Instantiates a new link.
         */
        public Link() {
        }

        @Override
        public Document jsGet_document() {
            return super.jsGet_document();
        }

        @Override
        public String getClassName() {
            return "Link";
        }
    }

    /**
     * Form functions.
     */
    static public class Form extends HTMLElement {

        /** The Constant serialVersionUID. */
        private static final long serialVersionUID = 1L;

        /** The controls. */
        private ElementArray _controls;

        /**
         * Instantiates a new form.
         */
        public Form() {
        }

        @Override
        public String getClassName() {
            return "Form";
        }

        /**
         * Js get name.
         *
         * @return the string
         */
        public String jsGet_name() {
            return getDelegate().getName();
        }

        /**
         * Js set name.
         *
         * @param name
         *            the name
         */
        public void jsSet_name(String name) {
            getDelegate().set("name", name);
        }

        /**
         * Js get action.
         *
         * @return the string
         */
        public String jsGet_action() {
            return getDelegate().getAction();
        }

        /**
         * Js set action.
         *
         * @param action
         *            the action
         */
        public void jsSet_action(String action) {
            getDelegate().setAction(action);
        }

        /**
         * Js get elements.
         *
         * @return the scriptable
         *
         * @throws EvaluatorException
         *             the evaluator exception
         * @throws JavaScriptException
         *             the java script exception
         */
        public Scriptable jsGet_elements() throws EvaluatorException, JavaScriptException {
            if (_controls == null) {
                initializeControls();
            }
            return _controls;
        }

        /**
         * Js function get elements by tag name.
         *
         * @param name
         *            the name
         *
         * @return the object
         *
         * @throws SAXException
         *             the SAX exception
         */
        public Object jsFunction_getElementsByTagName(String name) throws SAXException {
            return toElementArray(getDelegate().getElementsByTagName(name));
        }

        /**
         * Js function submit.
         *
         * @throws IOException
         *             Signals that an I/O exception has occurred.
         * @throws SAXException
         *             the SAX exception
         * @throws URISyntaxException
         *             the URI syntax exception
         */
        public void jsFunction_submit() throws IOException, SAXException, URISyntaxException {
            getDelegate().submit();
        }

        /**
         * Js function reset.
         *
         * @throws IOException
         *             Signals that an I/O exception has occurred.
         * @throws SAXException
         *             the SAX exception
         */
        public void jsFunction_reset() throws IOException, SAXException {
            getDelegate().reset();
        }

        /**
         * Initialize controls.
         *
         * @throws EvaluatorException
         *             the evaluator exception
         * @throws JavaScriptException
         *             the java script exception
         */
        private void initializeControls() throws EvaluatorException, JavaScriptException {
            ScriptableDelegate[] scriptables = getDelegate().getElementDelegates();
            Control[] controls = new Control[scriptables.length];
            for (int i = 0; i < controls.length; i++) {
                controls[i] = (Control) toScriptable(scriptables[i]);
            }
            _controls = (ElementArray) Context.getCurrentContext().newObject(this, "ElementArray");
            _controls.initialize(controls);
        }

        /**
         * Gets the delegate.
         *
         * @return the delegate
         */
        private WebForm.Scriptable getDelegate() {
            return (WebForm.Scriptable) _scriptable;
        }

    }

    /**
     * Javascript support for any control.
     */
    static public class Control extends JavaScriptEngine {

        /** The Constant serialVersionUID. */
        private static final long serialVersionUID = 1L;

        /** The form. */
        private Form _form;

        /**
         * Instantiates a new control.
         */
        public Control() {
        }

        @Override
        public String getClassName() {
            return "Control";
        }

        /**
         * Js get form.
         *
         * @return the form
         */
        public Form jsGet_form() {
            return _form;
        }

        /**
         * Js function focus.
         */
        public void jsFunction_focus() {
        }

        /**
         * Js function select.
         */
        public void jsFunction_select() {
        }

        /**
         * click via javascript.
         *
         * @throws IOException
         *             Signals that an I/O exception has occurred.
         * @throws SAXException
         *             the SAX exception
         * @throws URISyntaxException
         *             the URI syntax exception
         */
        public void jsFunction_click() throws IOException, SAXException, URISyntaxException {
            getDelegate().click();
        }

        /**
         * Gets the delegate.
         *
         * @return the delegate
         */
        private Input getDelegate() {
            return (Input) _scriptable;
        }

        /**
         * Support getting value of arbitrary attribute.
         *
         * @param attributeName
         *            the attribute name
         *
         * @return the object
         *
         * @throws JavaScriptException
         *             the java script exception
         */
        public Object jsFunction_getAttribute(String attributeName) throws JavaScriptException {
            return getDelegate().get(attributeName);
        }

        /**
         * Support getting value of arbitrary attribute.
         *
         * @param attributeName
         *            the attribute name
         * @param value
         *            the value
         *
         * @throws JavaScriptException
         *             the java script exception
         */
        public void jsFunction_setAttribute(String attributeName, Object value) throws JavaScriptException {
            getDelegate().setAttribute(attributeName, value);
        }

        /**
         * Support getting value of arbitrary attribute.
         *
         * @param attributeName
         *            the attribute name
         *
         * @throws JavaScriptException
         *             the java script exception
         */
        public void jsFunction_removeAttribute(String attributeName) throws JavaScriptException {
            getDelegate().removeAttribute(attributeName);
        }

        /**
         * Allow calling onchange() from within a JavaScript function.
         *
         * @throws JavaScriptException
         *             the java script exception
         */
        public void jsFunction_onchange() throws JavaScriptException {
            Input myInput = this.getDelegate();
            myInput.sendOnChangeEvent();
        }

        @Override
        void initialize(JavaScriptEngine parent, ScriptableDelegate scriptable)
                throws JavaScriptException, EvaluatorException, SAXException {
            super.initialize(parent, scriptable);
            if (parent instanceof Form) {
                _form = (Form) parent;
            }
        }

    }

    /**
     * The Class Options.
     */
    static public class Options extends JavaScriptEngine {

        /** The Constant serialVersionUID. */
        private static final long serialVersionUID = 1L;

        /**
         * Instantiates a new options.
         */
        public Options() {
        }

        @Override
        public String getClassName() {
            return "Options";
        }

        /**
         * Js get length.
         *
         * @return the int
         */
        public int jsGet_length() {
            return getDelegate().getLength();
        }

        /**
         * Js set length.
         *
         * @param length
         *            the length
         */
        public void jsSet_length(int length) {
            getDelegate().setLength(length);
        }

        @Override
        public void put(int i, Scriptable scriptable, Object object) {
            if (object == null) {
                getDelegate().put(i, null);
            } else {
                if (!(object instanceof Option)) {
                    throw new IllegalArgumentException("May only add an Option to this array");
                }
                Option option = (Option) object;
                getDelegate().put(i, option.getDelegate());
            }
        }

        /**
         * Gets the delegate.
         *
         * @return the delegate
         */
        private SelectionOptions getDelegate() {
            return (SelectionOptions) _scriptable;
        }

    }

    /**
     * The Class Option.
     */
    static public class Option extends JavaScriptEngine {

        /** The Constant serialVersionUID. */
        private static final long serialVersionUID = 1L;

        /**
         * Instantiates a new option.
         */
        public Option() {
        }

        @Override
        public String getClassName() {
            return "Option";
        }

        /**
         * Js constructor.
         *
         * @param text
         *            the text
         * @param value
         *            the value
         * @param defaultSelected
         *            the default selected
         * @param selected
         *            the selected
         */
        public void jsConstructor(String text, String value, boolean defaultSelected, boolean selected) {
            _scriptable = WebResponse.newDelegate("Option");
            getDelegate().initialize(text, value, defaultSelected, selected);
        }

        /**
         * Js get index.
         *
         * @return the int
         */
        public int jsGet_index() {
            return getDelegate().getIndex();
        }

        /**
         * Js get text.
         *
         * @return the string
         */
        public String jsGet_text() {
            return getDelegate().getText();
        }

        /**
         * Js set text.
         *
         * @param text
         *            the text
         */
        public void jsSet_text(String text) {
            getDelegate().setText(text);
        }

        /**
         * Js get value.
         *
         * @return the string
         */
        public String jsGet_value() {
            return getDelegate().getValue();
        }

        /**
         * Js set value.
         *
         * @param value
         *            the value
         */
        public void jsSet_value(String value) {
            getDelegate().setValue(value);
        }

        /**
         * Js get selected.
         *
         * @return true, if successful
         */
        public boolean jsGet_selected() {
            return getDelegate().isSelected();
        }

        /**
         * Js set selected.
         *
         * @param selected
         *            the selected
         */
        public void jsSet_selected(boolean selected) {
            getDelegate().setSelected(selected);
        }

        /**
         * Js get default selected.
         *
         * @return true, if successful
         */
        public boolean jsGet_defaultSelected() {
            return getDelegate().isDefaultSelected();
        }

        /**
         * Gets the delegate.
         *
         * @return the delegate
         */
        SelectionOption getDelegate() {
            return (SelectionOption) _scriptable;
        }
    }

}

/**
 * special exception for the Rhino Javscript engine
 */
class RhinoException extends RuntimeException {

    /** The serial version uid. */
    private static final long serialVersionUID = 1L;
    /** The cause. */
    private Exception _cause;

    /**
     * Instantiates a new rhino exception.
     *
     * @param cause
     *            the cause
     */
    public RhinoException(Exception cause) {
        _cause = cause;
    }

    @Override
    public String getMessage() {
        return "Rhino exception: " + _cause;
    }
}
