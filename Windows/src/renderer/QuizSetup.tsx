import { makePool } from '../shared/core';
import { AcademicCard, Icon } from './ui';
import {
    directions, EmptyState, emptyScopeMessage, lengths, scopes, SettingHeading,
    type PersistenceWarning, type QuizProps,
} from './quizShared';
import type { QuizSession } from './useQuizSession';

// 检测设置：出题方向、练习范围与科目、题目数量。
export function QuizSetup({ terms, progress, session, persistenceWarning }: Pick<QuizProps, 'terms' | 'progress'> & {
    session: QuizSession; persistenceWarning: PersistenceWarning;
}) {
    const { subjects, preferences, setPreferences, pool, requestedCount, starting, startQuiz } = session;
    return (
        <main className="scroll-surface learning-view" data-testid="quiz-setup">
            <div className="reading-column quiz-setup">
                <header className="page-heading">
                    <h1>用主动选择检验记忆</h1>
                    <p>每题四个选项，答题后立即查看释义和英文发音。</p>
                </header>

                <AcademicCard className="quiz-setting-card direction-card">
                    <SettingHeading title="出题方向" icon="arrow.left.arrow.right" />
                    <div className="picker-row"><span>出题方向</span><div className="segmented-control three-way" role="radiogroup" aria-label="出题方向" data-testid="quiz-direction">
                        {directions.map(direction => (
                            <button type="button" role="radio" aria-checked={preferences.direction === direction.value}
                                className={preferences.direction === direction.value ? 'is-active' : ''} key={direction.value}
                                onClick={() => setPreferences({ ...preferences, direction: direction.value })}>
                                {direction.title}
                            </button>
                        ))}
                    </div></div>
                </AcademicCard>

                <AcademicCard className="quiz-setting-card scope-card">
                    <SettingHeading title="练习范围" icon="scope" />
                    <div className="scope-grid" data-testid="quiz-scopes">
                        {scopes.map(scope => {
                            const count = makePool(terms, { ...preferences, scope: scope.value }, progress).length;
                            return (
                                <button type="button" key={scope.value} aria-pressed={preferences.scope === scope.value}
                                    className={`scope-option${preferences.scope === scope.value ? ' is-selected' : ''}`}
                                    onClick={() => setPreferences({ ...preferences, scope: scope.value })}>
                                    <Icon name={scope.icon} size={16} className="scope-icon" />
                                    <span className="scope-copy"><strong>{scope.title}</strong><small>{count} 个词</small></span>
                                </button>
                            );
                        })}
                    </div>
                    {preferences.scope === 'subject' && (
                        <label className="quiz-subject-picker">
                            <span>选择科目</span>
                            <select aria-label="选择科目" value={preferences.selectedSubjectID} data-testid="quiz-subject"
                                onChange={event => setPreferences({ ...preferences, selectedSubjectID: event.target.value })}>
                                {subjects.map(subject => (
                                    <option key={subject.id} value={subject.id}>
                                        {subject.name}（{makePool(terms, { ...preferences, scope: 'subject', selectedSubjectID: subject.id }, progress).length}）
                                    </option>
                                ))}
                            </select>
                        </label>
                    )}
                </AcademicCard>

                <AcademicCard className="quiz-setting-card length-card">
                    <SettingHeading title="题目数量" icon="number" />
                    <div className="picker-row"><span>题目数量</span><div className="segmented-control four-way" role="radiogroup" aria-label="题目数量" data-testid="quiz-length">
                        {lengths.map(length => (
                            <button type="button" role="radio" aria-checked={preferences.questionLength === length.value}
                                className={preferences.questionLength === length.value ? 'is-active' : ''} key={length.value}
                                onClick={() => setPreferences({ ...preferences, questionLength: length.value })}>
                                {length.title}
                            </button>
                        ))}
                    </div></div>
                    <label className="include-mastered-row">
                        <input type="checkbox" aria-label="包含已经掌握的词汇" checked={preferences.includeMastered}
                            onChange={event => setPreferences({ ...preferences, includeMastered: event.target.checked })} />
                        <span>包含已经掌握的词汇</span>
                    </label>
                </AcademicCard>

                {pool.length === 0 ? (
                    <EmptyState title="当前范围没有可练习的词汇" message={emptyScopeMessage(preferences.scope)} />
                ) : (
                    <button type="button" className="primary-button start-quiz" disabled={starting}
                        onClick={() => void startQuiz()} data-testid="start-quiz">
                        <span><Icon name="play.fill" size={13} />开始检测</span><small>{requestedCount} 题</small>
                    </button>
                )}
                {persistenceWarning}
            </div>
        </main>
    );
}
