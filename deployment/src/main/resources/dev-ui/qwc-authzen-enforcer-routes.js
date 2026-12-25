import { QwcHotReloadElement, html, css } from 'qwc-hot-reload-element';
import { JsonRpc } from 'jsonrpc';
import { columnBodyRenderer } from '@vaadin/grid/lit.js';
import '@vaadin/grid';
import '@vaadin/grid/vaadin-grid-sort-column.js';
import '@vaadin/text-field';
import '@vaadin/icon';
import 'qui-badge';
import { msg, updateWhenLocaleChanges } from 'localization';

/**
 * The routes bound to the AuthZEN policies, with what their requests are inferred to. The path variables are
 * placeholders: a request asks about its own values.
 */
export class QwcAuthzenEnforcerRoutes extends QwcHotReloadElement {
    jsonRpc = new JsonRpc(this);

    static styles = css`
        :host {
            display: flex;
            flex-direction: column;
            height: 100%;
        }
        .filter {
            margin: 0 5px;
        }
        .routes {
            height: 100%;
        }
        .note {
            color: var(--lumo-secondary-text-color);
            font-size: var(--lumo-font-size-s);
            padding: 5px 10px;
        }
        code {
            font-size: 85%;
        }
        .reason {
            white-space: normal;
            font-size: var(--lumo-font-size-s);
        }
    `;

    static properties = {
        _routes: { state: true },
        _unchecked: { state: true },
        _filtered: { state: true },
        _error: { state: true }
    };

    constructor() {
        super();
        updateWhenLocaleChanges(this);
        this._routes = null;
        this._unchecked = [];
        this._filtered = null;
        this._error = null;
    }

    connectedCallback() {
        super.connectedCallback();
        this.hotReload();
    }

    hotReload() {
        this.jsonRpc.getRoutes().then(response => {
            this._error = null;
            this._routes = response.result.routes;
            this._unchecked = response.result.unchecked;
            this._filtered = this._routes;
        }).catch(error => {
            this._error = error?.error?.message ?? String(error);
        });
    }

    render() {
        if (this._error) {
            return html`<span class="note">${this._error}</span>`;
        }
        if (!this._routes) {
            return html`<span class="note">${msg('Loading routes...', { id: 'quarkus-authzen-enforcer-loading-routes' })}</span>`;
        }
        if (this._routes.length === 0) {
            return html`<span class="note">${msg('No resource method is bound to an authzen policy.',
                { id: 'quarkus-authzen-enforcer-no-routes' })}</span>`;
        }
        return html`
            <vaadin-text-field class="filter"
                placeholder=${msg('Search', { id: 'quarkus-authzen-enforcer-search' })}
                @value-changed=${(e) => this._filter(e.detail.value)}>
                <vaadin-icon slot="prefix" icon="font-awesome-solid:magnifying-glass"></vaadin-icon>
            </vaadin-text-field>
            <vaadin-grid .items=${this._filtered} class="routes" theme="no-border row-stripes">
                <vaadin-grid-sort-column path="method" auto-width resizable
                    header=${msg('Method', { id: 'quarkus-authzen-enforcer-method' })}>
                </vaadin-grid-sort-column>
                <vaadin-grid-sort-column path="template" auto-width resizable
                    header=${msg('Route', { id: 'quarkus-authzen-enforcer-route' })}
                    ${columnBodyRenderer((route) => html`<code>${route.template}</code>`, [])}>
                </vaadin-grid-sort-column>
                <vaadin-grid-sort-column path="kind" auto-width resizable
                    header=${msg('Enforcement', { id: 'quarkus-authzen-enforcer-enforcement' })}
                    ${columnBodyRenderer((route) => this._kind(route), [])}>
                </vaadin-grid-sort-column>
                <vaadin-grid-column auto-width resizable
                    header=${msg('Request', { id: 'quarkus-authzen-enforcer-request' })}
                    ${columnBodyRenderer((route) => this._request(route), [])}>
                </vaadin-grid-column>
                <vaadin-grid-sort-column path="endpoint" auto-width resizable
                    header=${msg('Endpoint', { id: 'quarkus-authzen-enforcer-endpoint' })}
                    ${columnBodyRenderer((route) => this._endpoint(route), [])}>
                </vaadin-grid-sort-column>
                <vaadin-grid-sort-column path="policy" auto-width resizable
                    header=${msg('Policy', { id: 'quarkus-authzen-enforcer-policy' })}
                    ${columnBodyRenderer((route) => html`<code>${route.policy}</code>`, [])}>
                </vaadin-grid-sort-column>
            </vaadin-grid>
            ${this._renderUnchecked()}`;
    }

    _filter(term) {
        const search = (term || '').trim().toLowerCase();
        if (!search) {
            this._filtered = this._routes;
            return;
        }
        this._filtered = this._routes.filter(route =>
            [route.method, route.template, route.endpoint, route.policy, route.action, route.resourceType, route.kind]
                .some(value => value && value.toLowerCase().includes(search)));
    }

    _kind(route) {
        if (route.kind === 'EVALUATE') {
            return html`<qui-badge level="success" small>
                <span>${msg('Asks the PDP', { id: 'quarkus-authzen-enforcer-asks-the-pdp' })}</span></qui-badge>`;
        }
        if (route.kind === 'NOT_ENFORCED') {
            return html`<qui-badge level="warning" small>
                <span>${msg('Let through', { id: 'quarkus-authzen-enforcer-let-through' })}</span></qui-badge>`;
        }
        return html`<qui-badge level="error" small>
            <span>${msg('Denied without asking', { id: 'quarkus-authzen-enforcer-denied-without-asking' })}</span>
            </qui-badge>`;
    }

    _request(route) {
        if (route.kind === 'REFUSED') {
            return html`<span class="reason">${route.reason}</span>`;
        }
        if (route.kind === 'NOT_ENFORCED') {
            return html`<span class="reason">${msg('The action mapper exempts the method',
                { id: 'quarkus-authzen-enforcer-exempt-method' })}</span>`;
        }
        const action = route.action ?? '?';
        const resource = route.resourceType
            ? `${route.resourceType}:${route.resourceId}`
            : msg('known at request time', { id: 'quarkus-authzen-enforcer-resource-at-request-time' });
        const ancestors = route.ancestors.length > 0
            ? html` <span class="reason">${msg('in', { id: 'quarkus-authzen-enforcer-in' })}
                ${route.ancestors.map(a => `${a.type}:${a.id}`).join(' / ')}</span>`
            : '';
        return html`<code>${action}</code> <code>${resource}</code>${ancestors}`;
    }

    // The simple name of the class, the full one on hover; plain text, so that the column fits it
    _endpoint(route) {
        const simple = route.endpoint.substring(route.endpoint.lastIndexOf('.') + 1);
        const head = route.method !== route.declaredMethod
            ? html` <span class="reason">${msg('(served by the GET method)',
                { id: 'quarkus-authzen-enforcer-served-by-get' })}</span>`
            : '';
        return html`<code title="${route.endpoint}">${simple}</code>${head}`;
    }

    _renderUnchecked() {
        if (!this._unchecked || this._unchecked.length === 0) {
            return '';
        }
        return html`<div class="note">
            ${msg('Bound methods whose route only a request shows, such as methods of a sub-resource:',
                { id: 'quarkus-authzen-enforcer-unchecked' })}
            ${this._unchecked.map(method => html` <code>${method.endpoint}</code> (<code>${method.policy}</code>)`)}
        </div>`;
    }
}
customElements.define('qwc-authzen-enforcer-routes', QwcAuthzenEnforcerRoutes);
