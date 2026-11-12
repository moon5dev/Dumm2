import { useLayoutEffect, useState } from 'react';

const STORAGE_KEY = 'dumm2.appearance';
const ACCENTS = {
  blue: '파랑',
  teal: '청록',
  violet: '보라',
  amber: '호박',
};

type Appearance = { mode: 'light' | 'dark'; accent: keyof typeof ACCENTS };
const DEFAULT: Appearance = { mode: 'light', accent: 'blue' };

function storedAppearance(): Appearance {
  try {
    const saved = JSON.parse(localStorage.getItem(STORAGE_KEY) ?? 'null') as {
      mode?: unknown;
      accent?: unknown;
    } | null;
    if (
      saved &&
      (saved.mode === 'light' || saved.mode === 'dark') &&
      typeof saved.accent === 'string' &&
      Object.hasOwn(ACCENTS, saved.accent)
    ) {
      return { mode: saved.mode, accent: saved.accent as Appearance['accent'] };
    }
  } catch {
    // The default also covers unavailable storage and obsolete settings.
  }
  return DEFAULT;
}

export function ThemeMenu() {
  const [appearance, setAppearance] = useState(storedAppearance);

  useLayoutEffect(() => {
    document.documentElement.dataset.theme = appearance.mode;
    document.documentElement.dataset.accent = appearance.accent;
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(appearance));
    } catch {
      // Changing the current page still works with storage disabled.
    }
  }, [appearance]);

  return (
    <details
      className="theme-menu"
      onKeyDown={(event) => {
        if (event.key === 'Escape' && event.currentTarget.open) {
          event.currentTarget.open = false;
          event.currentTarget.querySelector('summary')?.focus();
        }
      }}
    >
      <summary className="button secondary">테마</summary>
      <div className="theme-panel panel stack">
        <strong>화면 테마</strong>
        <label>
          화면 모드
          <select
            value={appearance.mode}
            onChange={(event) =>
              setAppearance({
                ...appearance,
                mode: event.target.value === 'dark' ? 'dark' : 'light',
              })
            }
          >
            <option value="light">라이트</option>
            <option value="dark">다크</option>
          </select>
        </label>
        <label>
          강조색
          <select
            value={appearance.accent}
            onChange={(event) =>
              setAppearance({ ...appearance, accent: event.target.value as Appearance['accent'] })
            }
          >
            {Object.entries(ACCENTS).map(([value, label]) => (
              <option key={value} value={value}>
                {label}
              </option>
            ))}
          </select>
        </label>
      </div>
    </details>
  );
}
