import { useEffect, useState } from 'react';
import { sanitizeSelection, type ProgressData, type SpeechSettings, type Term } from '../shared/core';
import { RichMathText } from './RichMathText';
import { AcademicCard, Icon, KnowledgeAxis, PronunciationPanel, SelectableEnglish } from './ui';
import type { AudioController } from './useAudio';

// 词条详情：标题与发音、中文释义、掌握进度。
export function TermDetail({ term, progress, settings, audio, onFavorite }: {
    term: Term; progress: ProgressData; settings: SpeechSettings; audio: AudioController;
    onFavorite: (id: number) => Promise<void>;
}) {
    const [selectedText, setSelectedText] = useState('');
    const [favoriteError, setFavoriteError] = useState('');
    const streak = Math.min(progress.correctStreak[term.id] ?? 0, 3);
    const favorite = progress.favoriteIDs.includes(term.id);
    const status = progress.masteredIDs.includes(term.id)
        ? { label: '已掌握', icon: 'checkmark.seal.fill', tint: 'var(--green)' }
        : progress.wrongIDs.includes(term.id)
            ? { label: '待复习', icon: 'arrow.counterclockwise.circle.fill', tint: 'var(--red)' }
            : streak > 0
                ? { label: '学习中', icon: 'circle.lefthalf.filled', tint: 'var(--blue)' }
                : { label: '未检测', icon: 'circle.dashed', tint: 'rgba(20,33,61,.62)' };
    const selection = sanitizeSelection(selectedText);

    useEffect(() => () => audio.stop(), [audio.stop]);

    return (
        <article className="content-column term-detail" data-testid="term-detail">
            <header className="detail-badges">
                <span className="section-badge"><Icon name="function" />{term.subjectName}</span>
                {term.important && <span className="section-badge important"><Icon name="bookmark.fill" />重点词汇</span>}
                <span className="term-reference">#{term.id}</span>
            </header>

            <AcademicCard emphasized={term.important} className="term-main-card">
                <h1 className="term-title">{term.chinese}</h1>
                <SelectableEnglish term={term} onSelection={setSelectedText} className="detail-english" />
                <p className="term-hint caption muted">双击选择单词，或拖动选择词组；下方可分别试听英美发音并对照音标。</p>
                <p className="shortcut-hint caption muted">←／↑ 上一个 · →／↓ 下一个</p>
                <PronunciationPanel term={term} settings={settings} audio={audio} />
                <div className="speech-actions">
                    <button type="button" className="primary-button button-large" data-testid="speak-full"
                        onMouseDown={event => event.preventDefault()} onClick={() => void audio.play(term.speechText)}>
                        <Icon name="speaker.wave.2.fill" />朗读完整词组
                    </button>
                    <button type="button" className="secondary-button button-large" data-testid="speak-selection"
                        title={selection ? `朗读：${selectedText}` : '先双击单词或拖动选择一段英文'}
                        disabled={!selection} onMouseDown={event => event.preventDefault()}
                        onClick={() => { if (selection) void audio.play(selectedText); }}>
                        <Icon name="text.cursor" />朗读所选
                    </button>
                    <button type="button" className="secondary-button button-large" data-testid="favorite-button"
                        onClick={async () => {
                            try { await onFavorite(term.id); setFavoriteError(''); }
                            catch (error) { setFavoriteError(error instanceof Error ? error.message : '收藏状态保存失败。'); }
                        }}>
                        <Icon name={favorite ? 'star.fill' : 'star'} />{favorite ? '取消收藏' : '收藏'}
                    </button>
                </div>
                {favoriteError && <p className="persistence-error" role="alert">{favoriteError}</p>}
            </AcademicCard>

            <AcademicCard className="definition-card">
                <h2>中文释义</h2>
                <p className="definition-text"><RichMathText source={term.definition}/></p>
            </AcademicCard>

            <AcademicCard className="term-progress-card">
                <div className="term-progress-heading">
                    <h2 style={{ color: status.tint }}><Icon name={status.icon} />{status.label}</h2>
                    <span className="term-streak caption muted" data-testid="term-streak">连续答对 {streak} / 3</span>
                </div>
                <KnowledgeAxis value={streak / 3} tint={status.tint} />
                <p className="caption muted">连续答对 3 次后标记为已掌握；答错会自动加入错题复习。</p>
            </AcademicCard>
        </article>
    );
}
