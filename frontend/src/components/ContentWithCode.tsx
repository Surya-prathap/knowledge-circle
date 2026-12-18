import { parseContent } from '../utils/codeBlocks'
import CodeBlock from './CodeBlock'
import './ContentWithCode.css'

interface ContentWithCodeProps {
  /** Stored question or answer text, with optional fenced code blocks. */
  content: string
  /** Existing text class to keep the current look on question and answer text. */
  className?: string
}

/**
 * Renders stored text as React text with fenced code blocks as CodeBlock.
 * Text without fences renders the same as a plain paragraph.
 */
function ContentWithCode({ content, className = '' }: ContentWithCodeProps) {
  const segments = parseContent(content)
  if (segments.length === 0) return null

  return (
    <>
      {segments.map((segment, index) =>
        segment.type === 'code' ? (
          <CodeBlock
            key={index}
            code={segment.code}
            language={segment.language}
            label={segment.label}
          />
        ) : (
          <p
            key={index}
            className={`content-with-code__text${className ? ` ${className}` : ''}`}
          >
            {segment.value}
          </p>
        ),
      )}
    </>
  )
}

export default ContentWithCode
