/* Shared button help. Delegated events cover controls inserted after page load. */
(() => {
  'use strict';
  const selector = 'button, a.btn, [role="button"], input[type="button"], input[type="submit"], input[type="reset"], [data-help-open], [data-logout], [data-license-link], .nav a, .nav summary';
  const labels = {
    "Chart of Accounts": "Go to the Chart of Accounts.",
    "Dashboard": "Go to the financial dashboard.",
    "Journalizing": "Go to the journal entry list.",
    "General Ledger": "Go to the general ledger.",
    "Financial Reports": "Go to the financial reports menu.",
    "Event Logs": "View the recorded changes to accounts.",
    "Admin Tools": "Expand or collapse administrative tools.",
    "User Management": "Manage application user accounts.",
    "Pending Requests": "Review pending account requests.",
    "Email Users": "Compose an email to an application user.",
    "Add Account": "Open the form to create an account.",
    "Add User": "Open the form to create a user.",
    "Account Details": "View the selected account details.",
    "Account Report": "Open the chart of accounts report.",
    "Access Requests": "Review user access requests.",
    "Adjusting Entries": "Go to the adjusting journal list.",
    "Adjusting Entry Status": "View adjusting entries by approval status.",
    "All Ledgers Report": "Open the report for all account ledgers.",
    "All Reports": "Return to the available reports.",
    "All Users": "Display all user accounts.",
    "Approved": "Show approved entries.",
    "Pending": "Show entries awaiting approval.",
    "Rejected": "Show rejected entries.",
    "Draft": "Show entries saved as drafts.",
    "Choose Picture": "Select a profile image file.",
    "Change profile picture": "Choose a new profile image.",
    "Clear": "Clear the current input.",
    "Create Adjusting Entry": "Start a new adjusting journal draft.",
    "Create Entry": "Start a new journal draft.",
    "Deactivate": "Deactivate the selected record.",
    "Reactivate": "Restore access to the selected record.",
    "Download HTML": "Save the report as an HTML file.",
    "Download PDF": "Save the report as a PDF file.",
    "Edit Account": "Open the selected account for editing.",
    "Edit Journal": "Open this journal for editing.",
    "Email": "Compose an email for this record.",
    "Email Account": "Compose an email about this account.",
    "Expired Passwords": "Show users with expired passwords.",
    "Expiring Soon": "Show users whose passwords expire soon.",
    "Generate / Refresh": "Generate the report using the selected dates.",
    "Journal Report": "Open the journal report.",
    "Journal Status": "View journal entries by approval status.",
    "Ledger Report": "Open the ledger report.",
    "Load More Events": "Display additional recorded events.",
    "Load More Posted Entries": "Display additional posted journal entries.",
    "Print": "Open the browser print dialog.",
    "Save Account": "Save the account information.",
    "Save Suspension": "Save the selected user suspension dates.",
    "Save User": "Save the user information.",
    "View Drafts": "Display saved journal drafts.",
    "View Ledger": "Open the ledger for the selected account.",
    "View PDF": "Preview the generated PDF in a browser tab.",
    "View Report": "Open the selected report.",
    "Open Post-Closing Trial Balance": "Open the trial balance after closing entries are posted.",
    "Update Line": "Save changes to the selected journal line.",
    "Remove": "Remove the selected item.",

    'Sign In': 'Sign in to your Big Buckz account.',
    'New User? Click Here': 'Request a new Big Buckz account.',
    'Save Draft': 'Save the journal as a draft without submitting it for approval.',
    'Submit for Approval': 'Send the journal to a manager for review.',
    'Approve': 'Approve the selected item.', 'Reject': 'Reject the selected item.',
    'Reject Journal': 'Confirm rejection of this journal.',
    'Add Line': 'Add the entered debit or credit line to this journal.',
    'Reset Lines': 'Remove the saved draft journal lines after confirmation.',
    'Upload Selected': 'Upload the selected source documents.',
    'Send Email': 'Send the composed email to the selected recipient.',
    'Apply Filters': 'Refresh the displayed results using the selected filters.',
    'Clear Filters': 'Remove the selected filters.',
    'Clear All': 'Clear the inputs or filters in this section.',
    'Print / Save PDF': 'Open the print dialog to print or save a PDF.',
    'Download / Print PDF': 'Open the print dialog to print or save a PDF.',
    'Download CSV': 'Download the report as a CSV file.',
    'Download JSON': 'Download the report as a JSON file.',
    'Load More': 'Load additional results.', 'Calculator': 'Open the calculator.',
    'Cancel': 'Cancel the current action.', 'Close': 'Close this dialog.',
    'All': 'Show items with any status.', 'Review': 'Open this item for review.',
    'Details': 'Open the selected record details.', 'View': 'View the selected record.',
    'Edit': 'Edit the selected record.', 'Download': 'Download the selected file.',
    'Continue': 'Continue to the next step.', 'Reset Password': 'Submit your new password.',
    'Verify Answers': 'Verify your security question answers.',
    'Submit Request': 'Submit your account request for review.'
  };
  const special = {
    applyAdjustmentFilters: 'Filter adjusting entries using the selected criteria.',
    applyJournalFilters: 'Filter journals using the selected criteria.',
    applyLedgerFilters: 'Filter ledger transactions using the selected criteria.',
    clearAdjustmentFilters: 'Clear the adjusting entry filters.',
    clearJournalFilters: 'Clear the journal filters.',
    clearLedgerFilters: 'Clear the ledger filters.',
    approveJournal: 'Approve this journal so it can be posted according to the journal workflow.',
    openReject: 'Open the journal rejection dialog.',
    saveAccount: 'Save the account details.',
    openAccountEmail: 'Open the email dialog for this account.'
  };
  const calc = { '+': 'Add', '-': 'Subtract', '*': 'Multiply', '/': 'Divide', '=': 'Calculate the result', C: 'Clear the calculator', '.': 'Enter a decimal point' };
  let active = null, originalTitle = null, timer = null, tip = null, focused = null;
  function description(el) {
    const label = (el.getAttribute('aria-label') || el.textContent || el.value || '').trim().replace(/\s+/g, ' ');
    let message = el.getAttribute('title') || el.getAttribute('data-tooltip');
    const normalize = value => (value || "").trim().replace(/[.!?]+$/, "").trim().toLowerCase();
    if (!message || normalize(message) === normalize(label)) {
      if (el.hasAttribute('data-calc')) {
        const key = el.dataset.calc; message = calc[key] || `Enter ${key}`;
      } else if (el.hasAttribute('data-mobile-menu')) message = 'Open or close the navigation menu.';
      else if (el.hasAttribute('data-preview')) message = 'Preview the attached source document.';
      else if (el.hasAttribute('data-download')) message = 'Download the attached source document.';
      else if (el.hasAttribute('data-edit-line')) message = 'Edit this journal line.';
      else if (el.hasAttribute('data-delete-line')) message = 'Remove this journal line.';
      else if (el.hasAttribute('data-help-topic')) message = `Show help for ${label}.`;
      else if (el.hasAttribute('data-status')) message = `Show ${label.toLowerCase()} entries${label === 'All' ? ' regardless of status' : ''}.`;
      else if (el.hasAttribute('data-license-link')) message = 'View third-party software licenses.';
      else if (el.hasAttribute('data-help-open')) message = 'Open Big Buckz help.';
      else if (el.hasAttribute('data-logout')) message = 'Sign out of Big Buckz.';
      else message = special[el.id] || labels[label] || (label.startsWith('Back to ') ? `Return to ${label.slice(8)}.` : label.startsWith('Open ') ? `View the ${label.slice(5)} page.` : el.matches('a[href]') ? `Go to ${label || 'the linked page'}.` : label ? `Use the ${label.replace(/[.!?]$/, '')} control.` : 'Activate this control.');
    }
    if (el.matches(':disabled, [aria-disabled="true"]')) message += ' Currently unavailable.';
    return message;
  }
  function hide() {
    clearTimeout(timer);
    if (active && originalTitle !== null && !active.hasAttribute('title')) active.setAttribute('title', originalTitle);
    if (tip) {
      if (typeof tip.hidePopover === 'function' && tip.matches(':popover-open')) tip.hidePopover();
      tip.remove(); tip = null;
    }
    active = null; originalTitle = null;
  }
  function show(el) {
    if (active !== el || !el.isConnected || !el.getClientRects().length) return;
    const message = description(el);
    originalTitle = el.getAttribute('title');
    el.removeAttribute('title');
    tip = document.createElement('div');
    tip.setAttribute('role', 'tooltip');
    tip.textContent = message;
    tip.style.cssText = 'position:fixed;inset:auto;margin:0;box-sizing:border-box;max-width:min(320px,calc(100vw - 16px));width:max-content;padding:7px 10px;border:0;border-radius:6px;background:#172033;color:#fff;font:500 12px/1.45 system-ui,sans-serif;white-space:normal;overflow-wrap:anywhere;box-shadow:0 3px 12px #0003;pointer-events:none;z-index:2147483647;';
    document.body.append(tip);
    if (typeof tip.showPopover === 'function') { tip.setAttribute('popover', 'manual'); try { tip.showPopover(); } catch { tip.removeAttribute('popover'); } }
    else if (el.closest('dialog[open]')) el.closest('dialog[open]').append(tip);
    const r = el.getBoundingClientRect(), t = tip.getBoundingClientRect();
    tip.style.left = `${Math.max(8, Math.min(r.left + (r.width - t.width) / 2, innerWidth - t.width - 8))}px`;
    tip.style.top = `${Math.max(8, r.top >= t.height + 12 ? r.top - t.height - 8 : Math.min(r.bottom + 8, innerHeight - t.height - 8))}px`;
  }
  function activate(el, delay) {
    if (el === active) return;
    hide();
    if (el) { active = el; timer = setTimeout(() => show(el), delay); }
  }
  // Hit-test instead of relying on click/hover handlers on disabled buttons.
  document.addEventListener('pointermove', event => {
    if (event.pointerType === 'touch') return;
    const el = document.elementFromPoint(event.clientX, event.clientY)?.closest(selector);
    activate(el || focused, 350);
  }, true);
  document.addEventListener('pointerout', event => { if (!event.relatedTarget) activate(focused, 0); }, true);
  document.addEventListener('focusin', event => {
    focused = event.target.closest?.(selector) || null;
    if (focused?.matches(':focus-visible')) activate(focused, 0);
  });
  document.addEventListener('focusout', () => { focused = null; hide(); });
  document.addEventListener('pointerdown', hide, true);
  document.addEventListener('keydown', event => { if (event.key === 'Escape') hide(); });
  window.addEventListener('resize', hide);
  window.addEventListener('scroll', hide, true);
  window.addEventListener('blur', hide);
  new MutationObserver(() => { if (active && (!active.isConnected || !active.getClientRects().length)) hide(); }).observe(document.body, {childList:true, subtree:true});
})();
