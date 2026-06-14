function sendStatus(status, message) {
    try {
        if (window.AndroidBridge) window.AndroidBridge.onStatus(status, message);
    } catch (ignored) {}
}

function waitFor(selectorList, callback, timeoutMs) {
    var selectors = Array.isArray(selectorList) ? selectorList : [selectorList];
    var elapsed = 0;
    var interval = setInterval(function () {
        var el = null;
        for (var i = 0; i < selectors.length; i++) {
            try { el = document.querySelector(selectors[i]); } catch(e) {}
            if (el) break;
        }
        if (el) {
            clearInterval(interval);
            callback(el);
        } else if ((elapsed += 500) >= (timeoutMs || 10000)) {
            clearInterval(interval);
            sendStatus('ERROR', 'Timed out. Could not find: ' + selectors.join(' | '));
        }
    }, 500);
}

sendStatus('STARTED', 'Script loaded on profile page');

// Multiple selector fallbacks for Naukri's edit button (they change CSS classes often)
var editBtnSelectors = [
    '.edit.icon',
    'span.editIcon',
    '[class*="editIcon"]',
    '[class*="edit-icon"]',
    'button[title*="Edit" i]',
    'span[title*="Edit" i]',
    '[aria-label*="edit basic" i]',
    '[aria-label*="edit profile" i]',
    '.widgetHead .icon.edit',
    '.profileSection .edit',
    'span.icon-edit',
    '[data-ga-track*="editBasicDetails"]'
];

waitFor(editBtnSelectors, function (editBtn) {
    editBtn.click();
    sendStatus('STEP_1', 'Clicked Edit button');

    // Name input field selectors
    var nameSelectors = ['#name', 'input[name="name"]', 'input[placeholder*="name" i]', '[data-testid="name"]'];
    waitFor(nameSelectors, function (nameInput) {
        sendStatus('STEP_2', 'Found name field');

        var original = nameInput.value;
        // Trigger React controlled input update
        var nativeInputValueSetter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set;
        nativeInputValueSetter.call(nameInput, original.trimEnd() + ' ');
        nameInput.dispatchEvent(new Event('input', { bubbles: true }));
        nameInput.dispatchEvent(new Event('change', { bubbles: true }));
        sendStatus('STEP_3', 'Triggered name field update');

        // Save button selectors
        var saveSelectors = [
            '#saveBasicDetailsBtn',
            'button[type="submit"]',
            '[class*="saveBtn"]',
            '[class*="save-btn"]',
            'button[title*="Save" i]',
            'button[aria-label*="save" i]',
            '[data-testid*="save"]'
        ];

        waitFor(saveSelectors, function (saveBtn) {
            sendStatus('STEP_4', 'Found Save button, waiting for it to enable...');
            var attempts = 0;
            var poll = setInterval(function () {
                if (!saveBtn.disabled) {
                    clearInterval(poll);
                    saveBtn.click();
                    sendStatus('DONE', 'Profile refresh complete!');
                } else if (++attempts > 16) {
                    clearInterval(poll);
                    saveBtn.removeAttribute('disabled');
                    saveBtn.click();
                    sendStatus('DONE', 'Forced save. Profile refresh complete!');
                }
            }, 500);
        }, 8000);
    }, 8000);
}, 15000);
