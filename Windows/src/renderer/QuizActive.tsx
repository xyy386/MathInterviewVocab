import { sanitizeSelection, type QuizQuestion } from '../shared/core';
import { RichMathText } from './RichMathText';
import { AcademicCard, Icon, PronunciationPanel, SelectableEnglish } from './ui';
import type { PersistenceWarning, QuizProps } from './quizShared';
import type { QuizSession } from './useQuizSession';

// 答题中：题干、四个选项（A–D）、作答反馈与发音。
export function QuizActive({ settings, audio, session, currentQuestion, persistenceWarning }: Pick<QuizProps, 'settings' | 'audio'> & {
    session: QuizSession; currentQuestion: QuizQuestion; persistenceWarning: PersistenceWarning;
}) {
    const {
        scrollRef, questionIndex, questions, correctCount, answeredCount, selectedOptionID, saving,
        feedbackSelection, setFeedbackSelection, selectAnswer, advance, setStage,
    } = session;
    const correct = selectedOptionID === currentQuestion.correctOptionID;
    return (
        <main ref={scrollRef} className="scroll-surface learning-view" data-testid="quiz-active">
            <div className="reading-column quiz-active">
                <div className="quiz-status-line">
                    <span className="quiz-counter">第 {questionIndex + 1} / {questions.length} 题</span>
                    <span className="quiz-correct-count">答对 {correctCount}</span>
                    <button type="button" className="secondary-button small-button" onClick={() => { audio.stop(); setStage('summary'); }}>结束本轮</button>
                </div>
                <progress className="quiz-progress" value={answeredCount} max={Math.max(questions.length, 1)} aria-label="检测进度" />
                <p className="shortcut-hint caption muted">A–D／1–4 选择 · Enter／→／↓ 继续</p>

                <AcademicCard emphasized className="quiz-question-card">
                    <span className="section-badge"><Icon name="questionmark" size={10} />{currentQuestion.direction === 'zhToEn' ? '选择对应英文' : '选择对应中文'}</span>
                    <h1 lang={currentQuestion.direction === 'zhToEn' ? 'zh-CN' : 'en'}><RichMathText source={currentQuestion.direction === 'zhToEn' ? currentQuestion.term.chinese : currentQuestion.term.english}/></h1>
                </AcademicCard>

                <div className="answer-list" data-testid="answer-options">
                    {currentQuestion.options.map((option, index) => {
                        const isCorrect = option.id === currentQuestion.correctOptionID;
                        const isSelected = option.id === selectedOptionID;
                        const revealed = selectedOptionID !== null;
                        const state = !revealed ? '' : isCorrect ? ' is-correct' : isSelected ? ' is-wrong' : ' is-muted';
                        const label = currentQuestion.direction === 'zhToEn' ? option.english : option.chinese;
                        return (
                            <button type="button" key={option.id} className={`answer-option${state}`} disabled={revealed}
                                aria-label={`选项 ${index + 1}，${label}`} onClick={() => void selectAnswer(option.id)} data-testid={`answer-option-${index + 1}`}>
                                <span className="answer-index">{String.fromCharCode(65 + index)}</span>
                                <span className="answer-label" lang={currentQuestion.direction === 'zhToEn' ? 'en' : 'zh-CN'}><RichMathText source={label} selectable={false}/></span>
                                {revealed && isCorrect && <Icon name="checkmark.circle.fill" size={15} className="answer-correct-icon" />}
                                {revealed && !isCorrect && isSelected && <Icon name="xmark.circle.fill" size={15} className="answer-wrong-icon" />}
                            </button>
                        );
                    })}
                </div>

                {selectedOptionID !== null && (
                    <AcademicCard emphasized className="answer-feedback" >
                        <div className={`feedback-result ${correct ? 'is-correct' : 'is-wrong'}`} data-testid="answer-feedback">
                            <Icon name={correct ? 'checkmark.circle.fill' : 'xmark.circle.fill'} size={13} /><strong>{correct ? '回答正确' : '回答错误'}</strong>
                        </div>
                        <h2>{currentQuestion.term.chinese}</h2>
                        <SelectableEnglish term={currentQuestion.term} onSelection={setFeedbackSelection} className="feedback-english" />
                        <PronunciationPanel term={currentQuestion.term} settings={settings} audio={audio} compact />
                        <div className="feedback-speech-actions">
                            <button type="button" className="secondary-button" onMouseDown={event => event.preventDefault()}
                                onClick={() => audio.play(currentQuestion.term.speechText)}>
                                <Icon name="speaker.wave.2.fill" size={13} />朗读完整词组
                            </button>
                            <button type="button" className="secondary-button" disabled={sanitizeSelection(feedbackSelection) === null}
                                onMouseDown={event => event.preventDefault()} onClick={() => audio.play(feedbackSelection)}>
                                <Icon name="text.cursor" size={13} />朗读所选
                            </button>
                        </div>
                        <p className="feedback-definition"><RichMathText source={currentQuestion.term.definition}/></p>
                        <button type="button" className="primary-button next-question" disabled={saving} onClick={advance} data-testid="next-question">
                            {questionIndex + 1 === questions.length ? '查看结果' : '下一题'}<Icon name="arrow.right" size={13} />
                        </button>
                    </AcademicCard>
                )}
                {persistenceWarning}
            </div>
        </main>
    );
}
