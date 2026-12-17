import {
    useEffect, useMemo, useRef, useState,
    type CSSProperties, type PointerEvent,
} from 'react';
import {
    filterTerms, subjectsFromTerms,
    type ProgressData, type SpeechSettings, type Term,
} from '../shared/core';
import { RichMathText } from './RichMathText';
import { AcademicCard, Icon, KnowledgeAxis } from './ui';
import { adjacentTermIndex, glossaryDirection, useKeyboardShortcuts } from './keyboard';
import type { AudioController } from './useAudio';
import { FilterCheck } from './GlossaryFilters';
import { GlossaryWelcome } from './GlossaryWelcome';
import { TermDetail } from './TermDetail';

export interface GlossaryViewProps {
    terms: Term[];
    progress: ProgressData;
    settings: SpeechSettings;
    audio: AudioController;
    onFavorite: (id: number) => Promise<void>;
    sidebarOpen: boolean;
    onSidebarToggle?: () => void;
    sidebarWidth: number;
    onSidebarResize: (width: number) => void;
}

export function GlossaryView({
    terms, progress, settings, audio, onFavorite,
    sidebarOpen, sidebarWidth, onSidebarResize, onSidebarToggle,
}: GlossaryViewProps) {
    const [query, setQuery] = useState('');
    const [subjectID, setSubjectID] = useState('');
    const [importantOnly, setImportantOnly] = useState(false);
    const [favoritesOnly, setFavoritesOnly] = useState(false);
    const [mistakesOnly, setMistakesOnly] = useState(false);
    const [selectedID, setSelectedID] = useState<number | null>(null);
    const [filterOpen, setFilterOpen] = useState(false);
    const menuRef = useRef<HTMLDetailsElement>(null);
    const listRef = useRef<HTMLDivElement>(null);
    const detailRef = useRef<HTMLElement>(null);
    const selectionRef = useRef<number | null>(null);
    const resizeCleanup = useRef<(() => void) | null>(null);
    const subjects = useMemo(() => subjectsFromTerms(terms), [terms]);
    const filtered = useMemo(() => filterTerms(terms, {
        query, subjectID: subjectID || null, importantOnly, favoritesOnly, mistakesOnly,
    }, progress), [terms, query, subjectID, importantOnly, favoritesOnly, mistakesOnly, progress]);
    const visibleTerms = useMemo(() => subjects.flatMap(subject => filtered.filter(term => term.subjectID === subject.id)), [subjects, filtered]);
    const selectedTerm = selectedID === null ? undefined : terms.find(term => term.id === selectedID);
    const toggleFilterCount = [importantOnly, favoritesOnly, mistakesOnly].filter(Boolean).length;
    const activeFilterCount = toggleFilterCount + (subjectID ? 1 : 0);
    const mastery = terms.length ? progress.masteredIDs.length / terms.length : 0;

    // 与 Mac 一致：筛选隐藏当前词条后回到欢迎页，不自动跳选第一条。
    useEffect(() => {
        if (selectedID !== null && !filtered.some(term => term.id === selectedID)) {
            audio.stop();
            selectionRef.current = null;
            setSelectedID(null);
        }
    }, [audio.stop, filtered, selectedID]);
    useEffect(() => {
        if (detailRef.current) detailRef.current.scrollTop = 0;
    }, [selectedID]);
    useEffect(() => {
        listRef.current?.querySelector(`[data-term-id="${selectedID}"]`)?.scrollIntoView({ block: 'nearest' });
    }, [selectedID, sidebarOpen]);
    useEffect(() => () => {
        audio.stop();
        resizeCleanup.current?.();
    }, [audio.stop]);
    useEffect(() => {
        if (!filterOpen) return;
        const closeOutside = (event: globalThis.PointerEvent) => {
            if (event.target instanceof Node && !menuRef.current?.contains(event.target)) setFilterOpen(false);
        };
        const closeOnEscape = (event: globalThis.KeyboardEvent) => {
            if (event.key === 'Escape') {
                setFilterOpen(false);
                menuRef.current?.querySelector('summary')?.focus();
            }
        };
        window.addEventListener('pointerdown', closeOutside);
        window.addEventListener('keydown', closeOnEscape);
        return () => {
            window.removeEventListener('pointerdown', closeOutside);
            window.removeEventListener('keydown', closeOnEscape);
        };
    }, [filterOpen]);

    const clearFilters = () => {
        setSubjectID('');
        setImportantOnly(false);
        setFavoritesOnly(false);
        setMistakesOnly(false);
        setFilterOpen(false);
    };
    const closeFilter = () => {
        setFilterOpen(false);
        menuRef.current?.querySelector('summary')?.focus();
    };
    const selectTerm = (id: number) => {
        if (id === selectionRef.current) return;
        audio.stop();
        window.getSelection()?.removeAllRanges();
        selectionRef.current = id;
        setSelectedID(id);
    };
    useKeyboardShortcuts(key => {
        const listFocused = listRef.current?.contains(document.activeElement);
        const direction = glossaryDirection(key);
        if (direction === null && (!listFocused || (key !== 'Home' && key !== 'End'))) return false;
        const index = visibleTerms.findIndex(term => term.id === selectionRef.current);
        const nextIndex = direction === null
            ? visibleTerms.length ? key === 'Home' ? 0 : visibleTerms.length - 1 : null
            : adjacentTermIndex(visibleTerms.length, index, direction);
        if (nextIndex === null) return false;
        const term = visibleTerms[nextIndex];
        selectTerm(term.id);
        if (listFocused) {
            listRef.current?.querySelector<HTMLButtonElement>(`[data-term-id="${term.id}"]`)?.focus({ preventScroll: true });
        }
        return true;
    }, key => visibleTerms.length > 0 && (glossaryDirection(key) !== null
        || ((key === 'Home' || key === 'End') && Boolean(listRef.current?.contains(document.activeElement)))));
    const startResize = (event: PointerEvent<HTMLDivElement>) => {
        if (event.button !== 0) return;
        event.preventDefault();
        resizeCleanup.current?.();
        const startX = event.clientX;
        const startWidth = sidebarWidth;
        const target = event.currentTarget;
        const pointerID = event.pointerId;
        target.setPointerCapture(pointerID);
        const move = (next: globalThis.PointerEvent) => {
            onSidebarResize(Math.max(320, Math.min(460, startWidth + next.clientX - startX)));
        };
        const cleanup = () => {
            window.removeEventListener('pointermove', move);
            window.removeEventListener('pointerup', cleanup);
            window.removeEventListener('pointercancel', cleanup);
            if (target.hasPointerCapture(pointerID)) target.releasePointerCapture(pointerID);
            resizeCleanup.current = null;
        };
        resizeCleanup.current = cleanup;
        window.addEventListener('pointermove', move);
        window.addEventListener('pointerup', cleanup);
        window.addEventListener('pointercancel', cleanup);
    };

    return (
        <div
            className={`glossary-layout${sidebarOpen ? '' : ' sidebar-collapsed'}`}
            style={{ '--sidebar-width': `${sidebarWidth}px` } as CSSProperties}
            data-testid="glossary-layout"
        >
            {sidebarOpen && (
                <aside className="term-sidebar" aria-label="专业词汇" data-testid="term-sidebar">
                    <div className="sidebar-controls">
                        <div className="pane-header">
                            <h2>专业词汇</h2>
                            {onSidebarToggle && <button type="button" className="icon-button subtle sidebar-toggle" title="隐藏词汇列表" aria-label="隐藏词汇列表" onClick={onSidebarToggle}><Icon name="sidebar" size={16}/></button>}
                        </div>
                        <div className="search-field">
                            <Icon name="magnifyingglass" />
                            <input
                                type="text"
                                role="searchbox"
                                aria-label="搜索中文、英文或释义"
                                placeholder="搜索中文、英文或释义"
                                value={query}
                                onChange={event => setQuery(event.target.value)}
                                data-testid="term-search"
                            />
                            {query && (
                                <button type="button" className="search-clear" aria-label="清除搜索" title="清除搜索" onClick={() => setQuery('')}>
                                    <Icon name="xmark.circle.fill" />
                                </button>
                            )}
                        </div>
                        <div className="filter-row">
                            <select aria-label="科目" value={subjectID} onChange={event => setSubjectID(event.target.value)} data-testid="subject-filter">
                                <option value="">全部科目（{terms.length}）</option>
                                {subjects.map(subject => <option key={subject.id} value={subject.id}>{subject.name}（{subject.count}）</option>)}
                            </select>
                            <details ref={menuRef} className="filter-menu" open={filterOpen}>
                                <summary
                                    aria-label={toggleFilterCount ? `筛选 ${toggleFilterCount}` : '筛选'}
                                    onClick={event => { event.preventDefault(); setFilterOpen(open => !open); }}
                                >
                                    <Icon name={toggleFilterCount ? 'line.3.horizontal.decrease.circle.fill' : 'line.3.horizontal.decrease'} />
                                    <span>{toggleFilterCount ? `筛选 ${toggleFilterCount}` : '筛选'}</span>
                                    <Icon name="chevron" size={12} />
                                </summary>
                                <div className="filter-panel" role="menu" aria-label="筛选词汇">
                                    <FilterCheck label="仅看重点" checked={importantOnly} onChange={value => { setImportantOnly(value); closeFilter(); }} />
                                    <FilterCheck label="仅看收藏" checked={favoritesOnly} onChange={value => { setFavoritesOnly(value); closeFilter(); }} />
                                    <FilterCheck label="仅看错题" checked={mistakesOnly} onChange={value => { setMistakesOnly(value); closeFilter(); }} />
                                    <hr />
                                    <button type="button" role="menuitem" disabled={!activeFilterCount} onClick={() => { clearFilters(); closeFilter(); }}>清除筛选</button>
                                </div>
                            </details>
                        </div>
                        <p className="result-count">显示 {filtered.length} / {terms.length} 个词汇</p>
                    </div>

                    <div ref={listRef} className="term-list" role="listbox" aria-label="词汇列表" tabIndex={selectedID === null ? 0 : -1} data-testid="term-list">
                        <AcademicCard className="sidebar-knowledge">
                            <div className="sidebar-knowledge-heading">
                                <div><h2>知识坐标</h2><p className="caption muted">已掌握 {progress.masteredIDs.length} 个词汇</p></div>
                                <strong>{Math.trunc(mastery * 100)}%</strong>
                            </div>
                            <KnowledgeAxis value={mastery} />
                        </AcademicCard>
                        {filtered.length ? subjects.map(subject => {
                            const subjectTerms = filtered.filter(term => term.subjectID === subject.id);
                            return subjectTerms.length ? (
                                <section className="list-section" role="group" key={subject.id} aria-label={subject.name}>
                                    <h3 className="list-section-title">{subject.name}</h3>
                                    {subjectTerms.map(term => (
                                        <button
                                            type="button" role="option" aria-selected={selectedID === term.id}
                                            tabIndex={selectedID === term.id ? 0 : -1}
                                            className={`term-row${selectedID === term.id ? ' is-selected' : ''}${term.important ? ' is-important' : ''}`}
                                            key={term.id} onClick={() => selectTerm(term.id)}
                                            data-term-id={term.id} data-testid={`term-row-${term.id}`}
                                        >
                                            <span className="term-id">{term.id}</span>
                                            <span className="term-labels">
                                                <span className="term-chinese">{term.chinese}{term.important && <span className="term-important">重点</span>}</span>
                                                <span className="term-english" lang="en"><RichMathText source={term.english} selectable={false}/></span>
                                            </span>
                                            <span className="row-status">
                                                {progress.favoriteIDs.includes(term.id) && <span className="favorite-status" role="img" aria-label="已收藏"><Icon name="star.fill" /></span>}
                                                {progress.masteredIDs.includes(term.id)
                                                    ? <span className="mastered-status" role="img" aria-label="已掌握"><Icon name="checkmark.seal.fill" /></span>
                                                    : progress.wrongIDs.includes(term.id) && <span className="wrong-status" role="img" aria-label="待复习"><Icon name="arrow.counterclockwise.circle.fill" /></span>}
                                            </span>
                                        </button>
                                    ))}
                                </section>
                            ) : null;
                        }) : (
                            <div className="empty-sidebar">
                                <Icon name="text.magnifyingglass" size={34} />
                                <h2>没有符合条件的词汇</h2>
                                <p>请更换搜索内容、科目或筛选条件。</p>
                            </div>
                        )}
                    </div>
                </aside>
            )}
            {sidebarOpen && (
                <div className="sidebar-resizer" role="separator" aria-label="调整侧栏宽度" aria-orientation="vertical"
                    aria-valuenow={Math.round(sidebarWidth)} aria-valuemin={320} aria-valuemax={460} tabIndex={0}
                    onPointerDown={startResize}
                    onKeyDown={event => {
                        if (event.key !== 'ArrowLeft' && event.key !== 'ArrowRight') return;
                        event.preventDefault();
                        onSidebarResize(Math.max(320, Math.min(460, sidebarWidth + (event.key === 'ArrowRight' ? 10 : -10))));
                    }} />
            )}
            <main ref={detailRef} className="detail-pane">
                {!sidebarOpen && onSidebarToggle && <button type="button" className="icon-button floating-pane-toggle sidebar-toggle" title="显示词汇列表" aria-label="显示词汇列表" onClick={onSidebarToggle}><Icon name="sidebar" size={16}/></button>}
                {selectedTerm
                    ? <TermDetail key={selectedTerm.id} term={selectedTerm} progress={progress} settings={settings} audio={audio} onFavorite={onFavorite} />
                    : <GlossaryWelcome terms={terms} progress={progress} />}
            </main>
        </div>
    );
}
