(() => {
  const header = document.getElementById('site-header');
  const menuToggle = document.getElementById('menu-toggle');
  const mobileMenu = document.getElementById('mobile-menu');
  const iconOpen = document.getElementById('menu-icon-open');
  const iconClose = document.getElementById('menu-icon-close');

  const setMenu = (open) => {
    mobileMenu.classList.toggle('hidden', !open);
    iconOpen.classList.toggle('hidden', open);
    iconClose.classList.toggle('hidden', !open);
    menuToggle.setAttribute('aria-expanded', String(open));
    menuToggle.setAttribute('aria-label', open ? 'Close menu' : 'Open menu');
  };

  menuToggle.addEventListener('click', () => {
    setMenu(mobileMenu.classList.contains('hidden'));
  });

  mobileMenu.querySelectorAll('a').forEach((link) => {
    link.addEventListener('click', () => setMenu(false));
  });

  document.addEventListener('keydown', (event) => {
    if (event.key === 'Escape' && !mobileMenu.classList.contains('hidden')) {
      setMenu(false);
      menuToggle.focus();
    }
  });

  window.addEventListener('resize', () => {
    if (window.matchMedia('(min-width: 768px)').matches) {
      setMenu(false);
    }
  });

  const updateHeader = () => {
    header.classList.toggle('is-scrolled', window.scrollY > 10);
  };

  updateHeader();
  window.addEventListener('scroll', updateHeader, { passive: true });

  const revealItems = Array.from(document.querySelectorAll('[data-reveal]'));
  const reduceMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;

  if (reduceMotion || !('IntersectionObserver' in window)) {
    revealItems.forEach((item) => item.classList.add('is-visible'));
  } else {
    const observer = new IntersectionObserver((entries) => {
      entries.forEach((entry) => {
        if (entry.isIntersecting) {
          entry.target.classList.add('is-visible');
          observer.unobserve(entry.target);
        }
      });
    }, { threshold: 0.08, rootMargin: '0px 0px -36px 0px' });

    revealItems.forEach((item) => observer.observe(item));
  }

  const tabButtons = Array.from(document.querySelectorAll('[data-doc-tab]'));
  const tabPanels = Array.from(document.querySelectorAll('[data-doc-panel]'));

  const activateTab = (name, moveFocus = false) => {
    const selectedButton = tabButtons.find((button) => button.dataset.docTab === name);

    if (!selectedButton) {
      return;
    }

    tabButtons.forEach((button) => {
      const selected = button === selectedButton;
      button.setAttribute('aria-selected', String(selected));
      button.tabIndex = selected ? 0 : -1;
    });

    tabPanels.forEach((panel) => {
      panel.hidden = panel.dataset.docPanel !== name;
    });

    if (moveFocus) {
      selectedButton.focus();
    }
  };

  activateTab('quickstart');

  tabButtons.forEach((button, index) => {
    button.addEventListener('click', () => activateTab(button.dataset.docTab));

    button.addEventListener('keydown', (event) => {
      if (event.key !== 'ArrowRight' && event.key !== 'ArrowLeft' && event.key !== 'Home' && event.key !== 'End') {
        return;
      }

      event.preventDefault();

      let nextIndex = index;
      if (event.key === 'ArrowRight') nextIndex = (index + 1) % tabButtons.length;
      if (event.key === 'ArrowLeft') nextIndex = (index - 1 + tabButtons.length) % tabButtons.length;
      if (event.key === 'Home') nextIndex = 0;
      if (event.key === 'End') nextIndex = tabButtons.length - 1;

      activateTab(tabButtons[nextIndex].dataset.docTab, true);
    });
  });

  document.querySelectorAll('[data-doc-jump]').forEach((link) => {
    link.addEventListener('click', () => activateTab(link.dataset.docJump));
  });

  const faqItems = Array.from(document.querySelectorAll('.faq-item'));

  faqItems.forEach((item) => {
    item.addEventListener('toggle', () => {
      if (item.open) {
        faqItems.forEach((other) => {
          if (other !== item) {
            other.open = false;
          }
        });
      }
    });
  });

  const form = document.getElementById('waitlist-form');
  const emailInput = document.getElementById('waitlist-email');
  const status = document.getElementById('waitlist-status');
  const submitButton = form.querySelector('button[type="submit"]');
  const storageKey = 'subos:waitlist';
  const baseStatusClass = 'mt-3 min-h-[18px] text-[12px] leading-relaxed';

  const readWaitlist = () => {
    try {
      const saved = JSON.parse(localStorage.getItem(storageKey) || '[]');
      return Array.isArray(saved) ? saved : [];
    } catch {
      return [];
    }
  };

  const setStatus = (message, tone = '') => {
    status.textContent = message;
    status.className = `${baseStatusClass}${tone ? ` ${tone}` : ''}`;
  };

  emailInput.addEventListener('input', () => {
    emailInput.removeAttribute('aria-invalid');
    if (status.textContent) {
      setStatus('');
    }
  });

  form.addEventListener('submit', async (event) => {
    event.preventDefault();

    const email = emailInput.value.trim().toLowerCase();
    const isValid = /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email);

    if (!isValid) {
      emailInput.setAttribute('aria-invalid', 'true');
      emailInput.focus();
      setStatus('Please enter a valid work email.', 'text-rust');
      return;
    }

    const entries = readWaitlist();
    if (entries.includes(email)) {
      setStatus('That email is already on the list.', 'text-muted');
      return;
    }

    emailInput.removeAttribute('aria-invalid');
    const endpoint = form.dataset.endpoint?.trim();

    if (endpoint) {
      submitButton.disabled = true;
      try {
        const response = await fetch(endpoint, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ email })
        });
        if (!response.ok) throw new Error('Request failed');
      } catch {
        submitButton.disabled = false;
        setStatus('Could not reach the waitlist. Please try again.', 'text-rust');
        return;
      }
      submitButton.disabled = false;
    }

    entries.push(email);
    try {
      localStorage.setItem(storageKey, JSON.stringify(entries));
    } catch {
      // Storage can be unavailable in private browsing; the form still confirms.
    }

    setStatus(`You're on the list. We'll reach out at ${email}.`, 'font-semibold text-moss');
    form.reset();
  });

  document.getElementById('year').textContent = new Date().getFullYear();
})();
