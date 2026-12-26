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

  const progressBar = document.getElementById('scroll-progress');
  let progressTicking = false;

  const updateProgress = () => {
    if (progressBar) {
      const max = document.documentElement.scrollHeight - window.innerHeight;
      const ratio = max > 0 ? Math.min(window.scrollY / max, 1) : 0;
      progressBar.style.transform = `scaleX(${ratio})`;
    }
    progressTicking = false;
  };

  const requestProgress = () => {
    if (!progressTicking) {
      progressTicking = true;
      requestAnimationFrame(updateProgress);
    }
  };

  updateProgress();
  window.addEventListener('scroll', requestProgress, { passive: true });
  window.addEventListener('resize', requestProgress);

  const formatCount = (value, element) => {
    const decimals = Number(element.dataset.countDecimals || 0);
    const prefix = element.dataset.countPrefix || '';
    const suffix = element.dataset.countSuffix || '';
    const number = Number(value).toLocaleString('en-US', {
      minimumFractionDigits: decimals,
      maximumFractionDigits: decimals
    });
    return `${prefix}${number}${suffix}`;
  };

  const animateCounts = (scope) => {
    if (reduceMotion) {
      return;
    }

    scope.querySelectorAll('[data-count]').forEach((element) => {
      if (element.dataset.counted) {
        return;
      }
      element.dataset.counted = 'true';

      const target = Number(element.dataset.count);
      if (!Number.isFinite(target)) {
        return;
      }

      const duration = 900;
      const start = performance.now();

      const tick = (now) => {
        const progress = Math.min((now - start) / duration, 1);
        const eased = 1 - Math.pow(1 - progress, 3);
        element.textContent = formatCount(target * eased, element);
        if (progress < 1) {
          requestAnimationFrame(tick);
        } else {
          element.textContent = formatCount(target, element);
        }
      };

      requestAnimationFrame(tick);
    });
  };

  if (reduceMotion || !('IntersectionObserver' in window)) {
    revealItems.forEach((item) => item.classList.add('is-visible'));
  } else {
    const observer = new IntersectionObserver((entries) => {
      entries.forEach((entry) => {
        if (entry.isIntersecting) {
          entry.target.classList.add('is-visible');
          animateCounts(entry.target);
          observer.unobserve(entry.target);
        }
      });
    }, { threshold: 0.08, rootMargin: '0px 0px -36px 0px' });

    revealItems.forEach((item) => observer.observe(item));
  }

  const finePointer = window.matchMedia('(pointer: fine)').matches;

  if (finePointer && !reduceMotion) {
    document.querySelectorAll('.feature-card').forEach((card) => {
      card.addEventListener('pointermove', (event) => {
        const rect = card.getBoundingClientRect();
        card.style.setProperty('--mx', `${event.clientX - rect.left}px`);
        card.style.setProperty('--my', `${event.clientY - rect.top}px`);
      });
      card.addEventListener('pointerleave', () => {
        card.style.removeProperty('--mx');
        card.style.removeProperty('--my');
      });
    });
  }

  const heroSection = document.getElementById('top');
  const floaters = Array.from(document.querySelectorAll('#top [data-float]'));

  if (heroSection && floaters.length && finePointer && !reduceMotion) {
    heroSection.addEventListener('pointermove', (event) => {
      const rect = heroSection.getBoundingClientRect();
      const x = ((event.clientX - rect.left) / rect.width - 0.5) * 2;
      const y = ((event.clientY - rect.top) / rect.height - 0.5) * 2;
      floaters.forEach((element) => {
        const depth = Number(element.dataset.float) || 0;
        element.style.translate = `${(x * depth).toFixed(2)}px ${(y * depth).toFixed(2)}px`;
      });
    });
    heroSection.addEventListener('pointerleave', () => {
      floaters.forEach((element) => {
        element.style.translate = '0px 0px';
      });
    });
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
