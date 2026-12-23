import assert from 'node:assert/strict'
import { describe, it } from 'node:test'
import {
  extractPlainText,
  extractProtectedMediaFromHtml,
  markdownToTipTapHtml,
  richHtmlToMarkdown,
} from '../src/converter/rich-text.js'

describe('TipTap HTML <-> Markdown converter with protected media placeholders', () => {
  const sampleHtml = [
    '<h1>旅行计划</h1>',
    '<p>出发前记得 <strong>检查护照</strong> 和 <u>签证</u>，重点：<mark data-color="rgba(250, 204, 21, 0.34)">提前两小时到机场</mark>。</p>',
    '<img src="https://appassets.androidplatform.net/files/note-1/ticket.jpg" alt="机票" data-scale="75">',
    '<ul data-type="taskList">',
    '<li data-type="taskItem" data-checked="true"><p>订机票</p></li>',
    '<li data-type="taskItem" data-checked="false"><p>订酒店</p></li>',
    '</ul>',
    '<div data-src="/files/note-1/itinerary.pdf" data-name="行程单.pdf" data-size="245760" data-mime="application/pdf" data-file-attachment="true" class="file-attachment-card"><div class="file-attachment-badge">PDF</div></div>',
    '<table><tbody><tr><th><p>日期</p></th><th><p>城市</p></th></tr><tr><td><p>Day 1</p></td><td><p>东京</p></td></tr></tbody></table>',
  ].join('\n')

  it('converts TipTap HTML to clean Markdown and protects images & attachments', () => {
    const { markdown, mediaItems } = richHtmlToMarkdown(sampleHtml)

    assert.equal(mediaItems.length, 2)
    assert.equal(mediaItems[0].placeholder, '[[kori-image:0]]')
    assert.equal(mediaItems[0].type, 'image')
    assert.equal(mediaItems[0].mediaPath, 'note-1/ticket.jpg')
    assert.equal(mediaItems[0].scale, 75)

    assert.equal(mediaItems[1].placeholder, '[[kori-attachment:0]]')
    assert.equal(mediaItems[1].type, 'attachment')
    assert.equal(mediaItems[1].name, '行程单.pdf')
    assert.equal(mediaItems[1].mediaPath, 'note-1/itinerary.pdf')

    assert.ok(markdown.includes('# 旅行计划'))
    assert.ok(markdown.includes('**检查护照**'))
    assert.ok(markdown.includes('<u>签证</u>'))
    assert.ok(markdown.includes('[[kori-image:0]]'))
    assert.ok(markdown.includes('- [x] 订机票'))
    assert.ok(markdown.includes('- [ ] 订酒店'))
    assert.ok(markdown.includes('[[kori-attachment:0]]'))
    assert.ok(markdown.includes('| 日期 | 城市 |'))
    assert.ok(!markdown.includes('appassets.androidplatform.net'))
  })

  it('restores exact original image & attachment HTML when converting Markdown back to TipTap HTML', () => {
    const { mediaItems } = extractProtectedMediaFromHtml(sampleHtml)
    const editedMarkdown = [
      '# 旅行计划（已更新）',
      '',
      '记得带充电宝和转换插头。',
      '',
      '[[kori-image:0]]',
      '',
      '- [x] 订机票',
      '- [x] 订酒店',
      '- [ ] 换日元',
      '',
      '[[kori-attachment:0]]',
      '',
      '#### 四级标题降级测试',
    ].join('\n')

    const html = markdownToTipTapHtml(editedMarkdown, mediaItems)

    assert.ok(html.includes(mediaItems[0].originalHtml))
    assert.ok(html.includes(mediaItems[1].originalHtml))
    assert.ok(!html.includes(`<p>${mediaItems[0].originalHtml}</p>`))
    assert.ok(!html.includes(`<p>${mediaItems[1].originalHtml}</p>`))

    assert.ok(html.includes('<ul data-type="taskList">'))
    assert.ok(html.includes('<li data-type="taskItem" data-checked="true"><p>订酒店</p></li>'))
    assert.ok(html.includes('<li data-type="taskItem" data-checked="false"><p>换日元</p></li>'))
    assert.ok(html.includes('<h3>四级标题降级测试</h3>'))
  })

  it('sanitizes dangerous script tags and javascript: links', () => {
    const md = 'Safe [link](javascript:alert(1)) <script>evil()</script> and [ok](https://example.com)'
    const html = markdownToTipTapHtml(md)
    assert.ok(!html.includes('<script'))
    assert.ok(!html.includes('javascript:'))
    assert.ok(html.includes('rel="noopener noreferrer nofollow"'))
    assert.ok(html.includes('href="https://example.com"'))
  })

  it('extracts plain text cleanly excluding attachment card boilerplate', () => {
    const plain = extractPlainText(sampleHtml, 'RICH_TEXT')
    assert.ok(plain.includes('旅行计划'))
    assert.ok(plain.includes('订机票'))
    assert.ok(!plain.includes('PDF'))
  })
})
