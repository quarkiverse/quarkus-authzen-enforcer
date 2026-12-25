import { LitElement, html, css } from 'lit';
import { JsonRpc } from 'jsonrpc';
import { columnBodyRenderer } from '@vaadin/grid/lit.js';
import '@vaadin/grid';
import '@vaadin/button';
import '@vaadin/icon';
import 'qui-badge';
import { msg, updateWhenLocaleChanges } from 'localization';

/**
 * The last requests that the enforcer handled, newest first, with each new one as it is handled. An entry names the
 * route and the outcome: no subject, resource or PDP response.
 */
export class QwcAuthzenEnforcerDecisions extends LitElement {
    jsonRpc = new JsonRpc(this);

    static styles = css`
        :host {
            display: flex;
            flex-direction: column;
            height: 100%;
        }
        .bar {
            display: flex;
            align-items: center;
            gap: 10px;
            padding-left: 5px;
        }
        .note {
            color: var(--lumo-secondary-text-color);
            font-size: var(--lumo-font-size-s);
        }
        .decisions {
            height: 100%;
        }
        code {
            font-size: 85%;
        }
        .detail {
            white-space: normal;
            font-size: var(--lumo-font-size-s);
        }
    `;

    // As many as the service keeps
    static MAX = 50;

    static properties = {
        _decisions: { state: true }
    };

    constructor() {
        super();
        updateWhenLocaleChanges(this);
        this._decisions = null;
    }

    connectedCallback() {
        super.connectedCallback();
        this.jsonRpc.getDecisions().then(response => {
            this._decisions = response.result;
        });
        this._stream = this.jsonRpc.streamDecisions().onNext(response => {
            this._decisions = [response.result, ...(this._decisions ?? [])].slice(0, QwcAuthzenEnforcerDecisions.MAX);
        });
    }

    disconnectedCallback() {
        this._stream?.cancel();
        super.disconnectedCallback();
    }

    render() {
        if (!this._decisions) {
            return html`<span class="note">${msg('Loading...', { id: 'quarkus-authzen-enforcer-loading' })}</span>`;
        }
        return html`
            <div class="bar">
                <vaadin-button theme="small tertiary" @click=${() => this._clear()}>
                    <vaadin-icon icon="font-awesome-solid:trash-can"></vaadin-icon>
                    ${msg('Clear', { id: 'quarkus-authzen-enforcer-clear' })}
                </vaadin-button>
                <span class="note">${msg('The last 50 requests that the enforcer of the extension handled, newest first. An Enforcer bean of the application reports none here.',
                    { id: 'quarkus-authzen-enforcer-decisions-note' })}</span>
            </div>
            <vaadin-grid .items=${this._decisions} class="decisions" theme="no-border row-stripes">
                <vaadin-grid-column auto-width resizable path="time"
                    header=${msg('Time', { id: 'quarkus-authzen-enforcer-time' })}
                    ${columnBodyRenderer((d) => html`<code title="${d.time}">${new Date(d.time).toLocaleTimeString()}</code>`, [])}>
                </vaadin-grid-column>
                <vaadin-grid-column auto-width resizable
                    header=${msg('Request', { id: 'quarkus-authzen-enforcer-request' })}
                    ${columnBodyRenderer((d) => this._request(d), [])}>
                </vaadin-grid-column>
                <vaadin-grid-column auto-width resizable
                    header=${msg('Outcome', { id: 'quarkus-authzen-enforcer-outcome' })}
                    ${columnBodyRenderer((d) => this._outcome(d.outcome), [])}>
                </vaadin-grid-column>
                <vaadin-grid-column auto-width resizable
                    header=${msg('Duration', { id: 'quarkus-authzen-enforcer-duration' })}
                    ${columnBodyRenderer((d) => html`${d.durationMillis.toFixed(1)} ms`, [])}>
                </vaadin-grid-column>
                <vaadin-grid-column flex-grow="1" resizable
                    header=${msg('Detail', { id: 'quarkus-authzen-enforcer-detail' })}
                    ${columnBodyRenderer((d) => html`<span class="detail">${d.reason ?? d.failure ?? ''}</span>`, [])}>
                </vaadin-grid-column>
            </vaadin-grid>`;
    }

    _request(decision) {
        if (decision.kind === 'PERMISSION' && !decision.route) {
            return html`<qui-badge small><span>${msg('permission check',
                { id: 'quarkus-authzen-enforcer-permission-check' })}</span></qui-badge>`;
        }
        return html`<code>${decision.method} ${decision.route}</code>`;
    }

    _outcome(outcome) {
        const levels = {
            PERMITTED: 'success',
            DENIED: 'error',
            NOT_ENFORCED: 'warning',
            UNAUTHENTICATED: 'error',
            REFUSED: 'error',
            FAILED: 'error',
            FAILED_OPEN: 'warning',
            CANCELLED: 'contrast'
        };
        return html`<qui-badge level="${levels[outcome] ?? 'contrast'}" small><span>${outcome}</span></qui-badge>`;
    }

    _clear() {
        this.jsonRpc.clearDecisions().then(response => {
            this._decisions = response.result;
        });
    }
}
customElements.define('qwc-authzen-enforcer-decisions', QwcAuthzenEnforcerDecisions);
