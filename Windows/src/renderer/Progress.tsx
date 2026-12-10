import { useEffect, useMemo } from 'react';
import { summarizeProgress } from '../shared/core';
import { RichMathText } from './RichMathText';
import { AcademicCard, Icon, KnowledgeAxis } from './ui';
import type { LearningProps } from './quizShared';

// 学习记录页：总体与分科掌握度、待复习错题。
export function ProgressView({ terms, progress, audio, persistenceError }: LearningProps & { persistenceError?: string | null }) {
    const summary = useMemo(() => summarizeProgress(terms, progress), [terms, progress]);
    const metrics = [
        { value: String(summary.attemptedCount), label: '已检测词汇', icon: 'checklist', color: 'var(--blue)' },
        { value: String(summary.masteredCount), label: '已掌握', icon: 'checkmark.seal.fill', color: 'var(--green)' },
        { value: String(summary.dueCount), label: '到期复习', icon: 'clock', color: '#b7791f' },
        { value: String(summary.wrongCount), label: '错题', icon: 'arrow.counterclockwise', color: 'var(--red)' },
        { value: `${summary.accuracyPercentage}%`, label: '总正确率', icon: 'percent', color: 'var(--navy)' },
    ];
    const wrongTerms = summary.wrongTerms.slice(0, 12);

    useEffect(() => () => audio.stop(), [audio.stop]);

    return (
        <main className="scroll-surface learning-view" data-testid="progress-view">
            <div className="reading-column progress-page">
                <header className="page-heading">
                    <h1>学习记录</h1>
                    <p>记录只保存在当前设备，不需要账号或网络。</p>
                </header>

                <div className="progress-metrics">
                    {metrics.map(metric => (
                        <AcademicCard className="progress-metric" key={metric.label}>
                            <span className="progress-metric-icon" style={{ color: metric.color }}><Icon name={metric.icon} size={15} /></span>
                            <strong>{metric.value}</strong>
                            <small>{metric.label}</small>
                        </AcademicCard>
                    ))}
                </div>

                <AcademicCard className="progress-overall">
                    <div className="progress-section-title"><h2>总体掌握度</h2><span>{summary.masteredCount} / {terms.length}</span></div>
                    <KnowledgeAxis value={summary.overallMastery} />
                    <p className="progress-srs-note" data-testid="srs-note">
                        按遗忘曲线安排复习：按时答对的间隔依次拉长，间隔达到 21 天即算掌握。
                        {summary.dueCount > 0 ? `现有 ${summary.dueCount} 个词到期，可在“检测”中选择“到期复习”。`
                            : summary.nextDue ? `下次到期：${new Date(summary.nextDue).toLocaleDateString('zh-CN')}。` : ''}
                    </p>
                </AcademicCard>

                <AcademicCard className="progress-subjects">
                    <h2>分科学习进度</h2>
                    {summary.subjects.map(subject => (
                        <div className="subject-progress-row" key={subject.id}>
                            <div className="subject-progress-heading">
                                <div><strong>{subject.name}</strong><small>{subject.englishName}</small></div>
                                <span>{subject.masteredCount} / {subject.count}</span>
                            </div>
                            <progress className="subject-progress-track" value={subject.fraction} max={1} aria-label={`${subject.name}掌握度`} />
                        </div>
                    ))}
                </AcademicCard>

                {progress.wrongIDs.length > 0 ? (
                    <AcademicCard className="progress-review">
                        <div className="progress-section-title"><h2>待复习错题</h2><span className="section-badge review-count">{progress.wrongIDs.length} 个</span></div>
                        {wrongTerms.map((term, index) => (
                            <div className="review-entry" key={term.id}>
                                <div className="review-row">
                                    <div><strong>{term.chinese}</strong><small><RichMathText source={term.english}/></small></div>
                                    <button type="button" className="borderless-button" aria-label={`播放 ${term.english} 的发音`} onClick={() => audio.play(term.speechText)}>
                                        <Icon name="speaker.wave.2.fill" size={13} />
                                    </button>
                                </div>
                                {index < wrongTerms.length - 1 && <hr className="review-divider" />}
                            </div>
                        ))}
                        {summary.wrongTerms.length > 12 && <p className="review-more">另有 {summary.wrongTerms.length - 12} 个错题，可在“词汇”中选择“仅看错题”。</p>}
                    </AcademicCard>
                ) : (
                    <AcademicCard className="progress-no-mistakes">
                        <Icon name="checkmark.circle.fill" size={13} /><strong>当前没有待复习词汇</strong>
                    </AcademicCard>
                )}

                {persistenceError && (
                    <AcademicCard className="persistence-error">
                        <Icon name="exclamationmark.triangle.fill" size={10} /><span>本地记录保存失败：{persistenceError}</span>
                    </AcademicCard>
                )}
            </div>
        </main>
    );
}
