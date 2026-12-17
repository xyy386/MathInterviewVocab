import { useCallback, useEffect, useState } from 'react';
import type { LoadPayload } from '../shared/api';
import type { ProgressData, QuizAttempt, QuizPreferences, SpeechSettings } from '../shared/core';
import { GlossaryView } from './Glossary';
import { ProgressView, QuizView } from './Learning';
import { SettingsView } from './Settings';
import { AppMark, Icon } from './ui';
import { useAudio } from './useAudio';
import { UpdateBanner } from './UpdateBanner';

type MainTab = 'glossary' | 'quiz' | 'progress';
type Page = MainTab | 'settings';
const tabs: { id: MainTab; label: string; icon: string }[] = [
  { id: 'glossary', label: '词汇', icon: 'book' },
  { id: 'quiz', label: '检测', icon: 'checkcircle' },
  { id: 'progress', label: '学习记录', icon: 'chart' },
];
const pageTitles: Record<Page, string> = { glossary: '词汇', quiz: '检测', progress: '学习记录', settings: '设置' };
// 与 WinUI NavigationView 一致：窗口足够宽时默认展开导航，较窄时收成图标栏。
const wideWindow = () => typeof window !== 'undefined' && window.innerWidth >= 1200;

export function App() {
  const [payload, setPayload] = useState<LoadPayload | null>(null);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [page, setPage] = useState<Page>('glossary');
  const [navExpanded, setNavExpanded] = useState(wideWindow);
  const [sidebarOpen, setSidebarOpen] = useState(true);
  const [sidebarWidth, setSidebarWidth] = useState(360);
  const audio = useAudio(payload?.settings ?? { accent: 'en-US', speed: 1 });

  useEffect(() => { document.title = page === 'settings' ? '设置 - 数学面试词汇' : '数学面试词汇'; }, [page]);

  useEffect(() => {
    let active = true;
    if (!window.vocab) { setError('请从“数学面试词汇”桌面应用启动。'); return; }
    const unsubscribe = window.vocab.onDataChanged(change => {
      setPayload(previous => previous ? { ...previous, ...change } : previous);
      setNotice('');
    });
    window.vocab.load().then(result => { if (active) setPayload(result); })
      .catch(error => { if (active) setError(message(error)); });
    return () => { active = false; unsubscribe(); };
  }, []);

  const navigate = useCallback((next: Page) => {
    setPage(current => {
      if (current !== next) audio.stop();
      return next;
    });
  }, [audio.stop]);

  useEffect(() => {
    const keyDown = (event: KeyboardEvent) => {
      if (!(event.ctrlKey || event.metaKey) || event.altKey || event.shiftKey) return;
      const target = event.target as HTMLElement | null;
      const editing = Boolean(target?.isContentEditable || ['INPUT', 'TEXTAREA', 'SELECT'].includes(target?.tagName ?? ''));
      // Ctrl+F：Windows 通用的“查找”，任何页面都跳到词汇搜索框。
      if (event.key.toLowerCase() === 'f') {
        event.preventDefault();
        setSidebarOpen(true);
        navigate('glossary');
        requestAnimationFrame(() => {
          const input = document.querySelector<HTMLInputElement>('[data-testid=term-search]');
          input?.focus(); input?.select();
        });
        return;
      }
      if (editing) return;
      const next = tabs[Number(event.key) - 1];
      if (next) { event.preventDefault(); navigate(next.id); }
      if (event.key === ',') { event.preventDefault(); navigate('settings'); }
    };
    window.addEventListener('keydown', keyDown);
    return () => window.removeEventListener('keydown', keyDown);
  }, [navigate]);

  async function mutate<T>(operation: () => Promise<T>, apply: (value: T) => void): Promise<void> {
    try { apply(await operation()); setNotice(''); }
    catch (error) { setNotice(message(error)); throw error; }
  }
  const setProgress = (progress: ProgressData) => setPayload(previous => previous ? { ...previous, progress } : previous);
  const onFavorite = (id: number) => mutate(() => window.vocab.toggleFavorite(id), setProgress);
  const onPreferences = (preferences: QuizPreferences) => mutate(() => window.vocab.updateQuizPreferences(preferences), setProgress);
  const onAnswer = (attempt: QuizAttempt) => mutate(() => window.vocab.recordAnswer(attempt), setProgress);
  const onSave = (settings: SpeechSettings) => mutate(() => window.vocab.saveSettings(settings), settings => setPayload(previous => previous ? { ...previous, settings } : previous));
  const onReset = () => mutate(() => window.vocab.resetProgress(), setProgress);

  if (error || !payload) return <div className="app-shell"><TitleBar/><main className="startup-state"><Icon name={error ? 'warning' : 'book'} size={32}/><h1>{error ? '无法启动应用' : '正在加载词汇…'}</h1>{error && <p>{error}</p>}</main></div>;

  return <div className={`app-shell ${navExpanded ? 'nav-expanded' : 'nav-compact'}`}>
    <TitleBar subtitle={page === 'glossary' ? undefined : pageTitles[page]}/>
    <div className="app-body">
      <nav className="nav-pane" aria-label="主导航">
        <button type="button" className="nav-item nav-toggle" aria-expanded={navExpanded}
          aria-label={navExpanded ? '收起导航' : '展开导航'} title={navExpanded ? '收起导航' : '展开导航'}
          onClick={() => setNavExpanded(value => !value)}><Icon name="menu" size={16}/></button>
        <div className="main-navigation" role="list">
          {tabs.map((item, index) => <button type="button" role="listitem" key={item.id}
            aria-current={page === item.id ? 'page' : undefined} title={`${item.label} (Ctrl+${index + 1})`}
            className={`nav-item${page === item.id ? ' is-selected' : ''}`} onClick={() => navigate(item.id)}>
            <Icon name={item.icon} size={16}/><span className="nav-label">{item.label}</span>
          </button>)}
        </div>
        <div className="nav-footer">
          <button type="button" className={`nav-item settings-toggle${page === 'settings' ? ' is-selected' : ''}`}
            aria-current={page === 'settings' ? 'page' : undefined} title="设置 (Ctrl+,)" onClick={() => navigate('settings')}>
            <Icon name="gear" size={16}/><span className="nav-label">设置</span>
          </button>
        </div>
      </nav>
      <div className="content-layer">
        {page !== 'settings' && <UpdateBanner onView={() => navigate('settings')}/>}
        {notice && <div className="info-bar is-error save-notice" role="alert"><Icon name="warning" size={16}/><span>{notice}</span>
          <button type="button" className="info-bar-close" aria-label="关闭提示" title="关闭" onClick={() => setNotice('')}><Icon name="cross" size={12}/></button></div>}
        <main className="main-content">
          {page === 'glossary' && <GlossaryView terms={payload.terms} progress={payload.progress} settings={payload.settings} audio={audio} onFavorite={onFavorite} sidebarOpen={sidebarOpen} sidebarWidth={sidebarWidth} onSidebarResize={setSidebarWidth} onSidebarToggle={() => setSidebarOpen(value => !value)}/>}
          {page === 'quiz' && <QuizView terms={payload.terms} progress={payload.progress} settings={payload.settings} audio={audio} onPreferences={onPreferences} onAnswer={onAnswer}/>}
          {page === 'progress' && <ProgressView terms={payload.terms} progress={payload.progress} audio={audio} persistenceError={payload.persistenceError || undefined}/>}
          {page === 'settings' && <SettingsView settings={payload.settings} progress={payload.progress} audio={audio} audioInfo={payload.audioInfo} onSave={onSave} onReset={onReset} error={notice || payload.persistenceError || undefined}/>}
        </main>
      </div>
    </div>
  </div>;
}

// 自绘标题栏只放图标与标题；最小化／最大化／关闭由系统 titleBarOverlay 提供，
// 因此保留 Windows 11 的贴靠布局、双击最大化与标题栏右键菜单。
function TitleBar({ subtitle }: { subtitle?: string }) {
  return <header className="title-bar">
    <AppMark/>
    <span className="title-bar-text">数学面试词汇{subtitle && <span className="title-bar-subtitle">{subtitle}</span>}</span>
  </header>;
}

function message(error: unknown): string {
  return error instanceof Error ? error.message : '本地记录保存失败，请检查磁盘权限。';
}
