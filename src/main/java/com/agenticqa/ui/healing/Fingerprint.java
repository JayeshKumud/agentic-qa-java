package com.agenticqa.ui.healing;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * What an element looked like the last time its selector worked. Healing compares page elements against it.
 * Empty values are stored as null and are ignored when scoring. Besides its attributes it keeps what stays when ids
 * and names change: its role, the name a user reads (its accessible name) and where it is (its container).
 *
 * @param tag            lowercase tag name, for example "input"
 * @param id             the id attribute
 * @param name           the name attribute
 * @param type           the type attribute
 * @param placeholder    the placeholder attribute
 * @param ariaLabel      the aria-label attribute
 * @param text           visible text, trimmed and cut to 80 characters (null for form fields)
 * @param classes        CSS classes
 * @param role           its role: the role attribute, else the one the browser gives it (an input is a textbox)
 * @param label          the text of its labels (getByLabel)
 * @param alt            the alt attribute (getByAltText)
 * @param title          the title attribute (getByTitle)
 * @param testId         the data-testid attribute (getByTestId)
 * @param accessibleName the name getByRole matches: aria-label, its labels, alt, its text (buttons, links ...),
 *                       title or placeholder
 * @param container      the nearest form, dialog, fieldset, landmark or element with an id around it:
 *                       {@code form#login}, {@code dialog Sign in}
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
@JsonIgnoreProperties(ignoreUnknown = true)
public record Fingerprint(String tag, String id, String name, String type, String placeholder,
                          String ariaLabel, String text, List<String> classes,
                          String role, String label, String alt, String title, String testId,
                          String accessibleName, String container) {

    /**
     * A fingerprint of the attributes only, without role, labels, accessible name or container.
     */
    public Fingerprint(String tag, String id, String name, String type, String placeholder, String ariaLabel,
                       String text, List<String> classes) {
        this(tag, id, name, type, placeholder, ariaLabel, text, classes, null, null, null, null, null, null, null);
    }

    /**
     * Browser code shared by the fingerprint and the locator hints: {@code roleOf(el)}, {@code nameOf(el, role)}
     * (the accessible name) and {@code containerOf(el)}. Simplified from the ARIA rules, enough to tell elements
     * apart. The same code as the TypeScript framework's Fingerprint.ts.
     */
    private static final String ACCESSIBILITY_JS = """
              const clean = s => (s || '').trim().replace(/\\s+/g, ' ');
              const attrOf = (e, n) => { const v = e.getAttribute(n); return v && v.trim() ? v.trim() : null; };
              const roleOf = e => {
                const explicit = (attrOf(e, 'role') || '').split(/\\s+/)[0];
                if (explicit) return explicit;
                const tag = e.tagName.toLowerCase();
                const type = (attrOf(e, 'type') || '').toLowerCase();
                if (tag === 'button') return 'button';
                if (tag === 'a' && e.hasAttribute('href')) return 'link';
                if (tag === 'input') {
                  if (['button', 'submit', 'reset', 'image'].includes(type)) return 'button';
                  if (type === 'checkbox' || type === 'radio') return type;
                  if (type === 'search') return 'searchbox';
                  if (type === 'number') return 'spinbutton';
                  if (type === 'range') return 'slider';
                  if (['', 'text', 'email', 'tel', 'url'].includes(type)) return 'textbox';
                  return null;
                }
                if (tag === 'textarea') return 'textbox';
                if (tag === 'select') return e.multiple || e.size > 1 ? 'listbox' : 'combobox';
                if (/^h[1-6]$/.test(tag)) return 'heading';
                if (tag === 'img' && attrOf(e, 'alt')) return 'img';
                return { option: 'option', li: 'listitem', tr: 'row', td: 'cell', th: 'columnheader', table: 'table',
                  dialog: 'dialog', nav: 'navigation', form: 'form', main: 'main', aside: 'complementary',
                  fieldset: 'group' }[tag] || null;
              };
              const labelsOf = e => {
                const by = (attrOf(e, 'aria-labelledby') || '').split(/\\s+/).map(id => id && document.getElementById(id)).filter(Boolean);
                return [...(e.labels || []), ...by].map(l => clean(l.innerText || l.textContent)).filter(Boolean);
              };
              const FROM_CONTENT = ['button', 'link', 'heading', 'cell', 'columnheader', 'option', 'menuitem', 'tab',
                'checkbox', 'radio', 'row', 'listitem'];
              const nameOf = (e, role) => attrOf(e, 'aria-label') || labelsOf(e).join(' ')
                || (e.tagName.toLowerCase() === 'img' ? attrOf(e, 'alt') : null)
                || (FROM_CONTENT.includes(role) ? clean(e.innerText).slice(0, 80) : null)
                || attrOf(e, 'title') || attrOf(e, 'placeholder');
              const CONTAINERS = ['form', 'dialog', 'fieldset', 'section', 'nav', 'aside', 'main', 'header', 'footer'];
              const CONTAINER_ROLES = ['form', 'dialog', 'alertdialog', 'group', 'region', 'navigation', 'toolbar',
                'tabpanel', 'menu', 'grid', 'search', 'complementary', 'banner'];
              const containerOf = e => {
                for (let p = e.parentElement; p && p !== document.body && p !== document.documentElement; p = p.parentElement) {
                  const tag = p.tagName.toLowerCase();
                  const role = attrOf(p, 'role');
                  if (!p.id && !CONTAINERS.includes(tag) && !CONTAINER_ROLES.includes(role)) continue;
                  const legend = tag === 'fieldset' ? p.querySelector(':scope > legend') : null;
                  const label = attrOf(p, 'aria-label') || labelsOf(p).join(' ') || (legend ? clean(legend.textContent) : '');
                  return clean(tag + (p.id ? '#' + p.id : '') + (label ? ' ' + label : '')).slice(0, 80);
                }
                return null;
              };
            """;

    /**
     * JavaScript that turns an element into the fields of this record. Used with evaluate.
     */
    static final String CAPTURE_JS = "el => {" + ACCESSIBILITY_JS + """
              const attr = n => attrOf(el, n);
              const formField = ['input', 'textarea', 'select'].includes(el.tagName.toLowerCase());
              const text = formField ? '' : (el.innerText || '').trim().replace(/\\s+/g, ' ').slice(0, 80);
              const label = labelsOf(el).join(' ').slice(0, 80);
              const role = roleOf(el);
              return {
                tag: el.tagName.toLowerCase(),
                id: el.id || null,
                name: attr('name'),
                type: attr('type'),
                placeholder: attr('placeholder'),
                ariaLabel: attr('aria-label'),
                text: text || null,
                classes: [...el.classList],
                role: role,
                label: label || null,
                alt: attr('alt'),
                title: attr('title'),
                testId: attr('data-testid'),
                accessibleName: (nameOf(el, role) || '').slice(0, 80) || null,
                container: containerOf(el)
              };
            }""";

    /**
     * JavaScript: Playwright locators for an element, best first, as {@code [method, ...arguments]}. They are
     * guesses; the healer suggests the first that finds exactly this element.
     */
    static final String LOCATOR_HINTS_JS = "el => {" + ACCESSIBILITY_JS + """
              const attr = n => attrOf(el, n);
              const tag = el.tagName.toLowerCase();
              const role = roleOf(el);
              const labels = labelsOf(el);
              // a name that is only the placeholder is suggested as getByPlaceholder, below
              const named = nameOf(el, role);
              const name = named === attr('placeholder') ? null : named;
              const text = ['input', 'textarea', 'select'].includes(tag) ? '' : clean(el.innerText);
              const hints = [];
              if (attr('data-testid')) hints.push(['getByTestId', attr('data-testid')]);
              if (role && name) hints.push(['getByRole', role, name]);
              if (labels.length) hints.push(['getByLabel', labels[0]]);
              if (attr('placeholder')) hints.push(['getByPlaceholder', attr('placeholder')]);
              if (attr('alt')) hints.push(['getByAltText', attr('alt')]);
              if (attr('title')) hints.push(['getByTitle', attr('title')]);
              if (text && text.length <= 80) hints.push(['getByText', text]);
              return hints;
            }""";
}
