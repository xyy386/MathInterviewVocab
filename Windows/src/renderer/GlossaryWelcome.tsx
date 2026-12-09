import { useMemo } from 'react';
import { subjectsFromTerms, type ProgressData, type Term } from '../shared/core';
import { AcademicCard, Metric } from './ui';

// 未选择词条时的词汇页欢迎面板。
export function GlossaryWelcome({ terms, progress }: { terms: Term[]; progress: ProgressData }) {
    const subjects = useMemo(() => subjectsFromTerms(terms), [terms]);
    return (
        <div className="content-column glossary-welcome" data-testid="glossary-welcome">
            <header className="welcome-title-group">
                <h1>数学专业面试</h1>
                <h2>英文专业词汇汇总</h2>
                <p className="muted">从左侧选择一个词汇，查看规范英文、中文释义并播放发音。</p>
            </header>
            <div className="welcome-metrics">
                <Metric value={String(terms.length)} label="全部词汇" color="var(--blue)" />
                <Metric value={String(terms.filter(term => term.important).length)} label="重点词汇" color="var(--blue)" />
                <Metric value={String(progress.masteredIDs.length)} label="已掌握" color="var(--blue)" />
            </div>
            <AcademicCard className="welcome-subjects">
                <h2>五个学习板块</h2>
                {subjects.map(subject => (
                    <div className="welcome-subject-row" key={subject.id}>
                        <span className="section-badge">{subject.name}</span>
                        <span className="muted">{subject.count} 词</span>
                    </div>
                ))}
            </AcademicCard>
        </div>
    );
}
