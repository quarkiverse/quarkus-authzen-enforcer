import { LitElement, html, css } from 'lit';
import { JsonRpc } from 'jsonrpc';
import '@vaadin/button';
import '@vaadin/icon';
import 'qui-badge';
import { msg, updateWhenLocaleChanges } from 'localization';

/**
 * The PDP that the extension is configured with, and the state that the client keeps: its circuit breakers and its
 * last metadata refresh. Opening the page does not contact the PDP.
 */
export class QwcAuthzenEnforcerPdp extends LitElement {
    jsonRpc = new JsonRpc(this);

    static styles = css`
        :host {
            display: flex;
            flex-direction: column;
            gap: 10px;
            padding: 10px 20px;
        }
        .fields {
            display: grid;
            grid-template-columns: 16em 1fr;
            gap: 8px 20px;
            align-items: center;
            justify-items: start;
        }
        .name {
            color: var(--lumo-secondary-text-color);
        }
        h3 {
            margin: 10px 0 0 0;
            font-size: var(--lumo-font-size-l);
        }
        .note {
            color: var(--lumo-secondary-text-color);
            font-size: var(--lumo-font-size-s);
        }
        .bar {
            display: flex;
        }
    `;

    static properties = {
        _pdp: { state: true }
    };

    constructor() {
        super();
        updateWhenLocaleChanges(this);
        this._pdp = null;
    }

    connectedCallback() {
        super.connectedCallback();
        this._refresh();
    }

    _refresh() {
        this.jsonRpc.getPdp().then(response => {
            this._pdp = response.result;
        });
    }

    render() {
        if (!this._pdp) {
            return html`<span class="note">${msg('Loading...', { id: 'quarkus-authzen-enforcer-loading' })}</span>`;
        }
        const status = this._pdp.status;
        return html`
            <div class="bar">
                <vaadin-button theme="small tertiary" @click=${() => this._refresh()}>
                    <vaadin-icon icon="font-awesome-solid:rotate"></vaadin-icon>
                    ${msg('Refresh', { id: 'quarkus-authzen-enforcer-refresh' })}
                </vaadin-button>
            </div>
            <div class="fields">
                ${this._row(msg('URL', { id: 'quarkus-authzen-enforcer-url' }), html`<code>${this._pdp.url}</code>`)}
                ${this._row(msg('Metadata discovery', { id: 'quarkus-authzen-enforcer-discovery' }),
                    this._pdp.discovery
                        ? msg('enabled', { id: 'quarkus-authzen-enforcer-enabled' })
                        : msg('disabled: the default paths', { id: 'quarkus-authzen-enforcer-disabled' }))}
            </div>
            ${status ? this._renderStatus(status)
                : html`<span class="note">${msg('The client of the application keeps no state.',
                    { id: 'quarkus-authzen-enforcer-no-status' })}</span>`}`;
    }

    _renderStatus(status) {
        return html`
            <h3>${msg('Circuit breakers', { id: 'quarkus-authzen-enforcer-breakers' })}</h3>
            <div class="fields">
                ${this._row(msg('Authorization API', { id: 'quarkus-authzen-enforcer-authorization-api' }),
                    this._breaker(status.authorizationApiBreaker))}
                ${status.metadataDiscoveryBreaker
                    ? this._row(msg('Metadata discovery', { id: 'quarkus-authzen-enforcer-discovery' }),
                        this._breaker(status.metadataDiscoveryBreaker))
                    : ''}
            </div>
            <h3>${msg('Last metadata refresh', { id: 'quarkus-authzen-enforcer-last-refresh' })}</h3>
            ${status.lastMetadataRefresh ? this._renderRefresh(status.lastMetadataRefresh)
                : html`<span class="note">${msg('None yet: the client discovers the metadata with the first request.',
                    { id: 'quarkus-authzen-enforcer-no-refresh' })}</span>`}`;
    }

    _renderRefresh(refresh) {
        const metadata = refresh.metadata;
        return html`<div class="fields">
            ${this._row(msg('Result', { id: 'quarkus-authzen-enforcer-result' }), this._result(refresh.result))}
            ${this._row(msg('Time', { id: 'quarkus-authzen-enforcer-time' }), refresh.time)}
            ${this._row(msg('Location', { id: 'quarkus-authzen-enforcer-location' }), html`<code>${refresh.location}</code>`)}
            ${refresh.failure ? this._row(msg('Failure', { id: 'quarkus-authzen-enforcer-failure' }), refresh.failure) : ''}
            ${metadata ? html`
                ${this._row('policy_decision_point', html`<code>${metadata.policyDecisionPoint}</code>`)}
                ${this._row('access_evaluation_endpoint', html`<code>${metadata.accessEvaluationEndpoint}</code>`)}
                ${this._optional('access_evaluations_endpoint', metadata.accessEvaluationsEndpoint)}
                ${this._optional('search_subject_endpoint', metadata.searchSubjectEndpoint)}
                ${this._optional('search_resource_endpoint', metadata.searchResourceEndpoint)}
                ${this._optional('search_action_endpoint', metadata.searchActionEndpoint)}
                ${metadata.capabilities.length > 0
                    ? this._row('capabilities', html`<code>${metadata.capabilities.join(', ')}</code>`) : ''}` : ''}
        </div>`;
    }

    _optional(name, value) {
        return value ? this._row(name, html`<code>${value}</code>`) : '';
    }

    _row(name, value) {
        return html`<span class="name">${name}</span><span>${value}</span>`;
    }

    _breaker(state) {
        const level = state === 'CLOSED' ? 'success' : state === 'OPEN' ? 'error' : 'warning';
        return html`<qui-badge level="${level}" small><span>${state}</span></qui-badge>`;
    }

    _result(result) {
        const level = result === 'FRESH' || result === 'DEFAULT_PATHS' ? 'success'
            : result === 'FAILED' ? 'error' : 'warning';
        return html`<qui-badge level="${level}" small><span>${result}</span></qui-badge>`;
    }
}
customElements.define('qwc-authzen-enforcer-pdp', QwcAuthzenEnforcerPdp);
