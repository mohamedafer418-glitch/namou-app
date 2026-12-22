const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const html = fs.readFileSync(path.join(__dirname, '..', 'index.html'), 'utf8');
function section(start, end) {
  const from = html.indexOf(start);
  const to = html.indexOf(end, from);
  assert.ok(from >= 0 && to > from);
  return html.slice(from, to);
}
function createApp(initial = []) {
  const elements = new Map();
  function element(selector) {
    if (!elements.has(selector)) elements.set(selector, {
      value: '', checked: false, style: { setProperty() {} }, textContent: '', innerHTML: '', children: [],
      appendChild(child) { this.children.push(child); },
      querySelectorAll() { return []; },
      addEventListener() {}
    });
    return elements.get(selector);
  }
  element('#taskFilter').value = 'all';
  const saved = [];
  const context = vm.createContext({
    initial, $, window: {}, document: { createElement: () => element(Symbol()) },
    catById: () => ({ color: 'green', label: 'عمل' }),
    escapeHtml: s => s, todayKey: () => 'today',
    storeSet: async (key, value) => saved.push([key, JSON.parse(JSON.stringify(value))]),
    renderCatChips() {}, openModal() {}, closeModal() {}, toast() {},
    updateProgress() {}, renderWeekStrip() {}, scheduleReminder() {}, stopFocusTimer() {},
    clearTimeout
  });
  function $(selector) { return element(selector); }
  vm.runInContext(`
    let tasks = initial, selectedCat = 'work', editingTaskId = null, activeFocus = null;
    ${section('  function renderTasks(){', '  function openLightbox(')}
    ${section('  function clearReminder(', '  // ---------- focus timer ----------')}
    ${section('  function openTaskEditor(', '  // ---------- progress + plant ----------')}
    globalThis.api = { renderTasks, openTaskEditor, addTask, removeTaskAttachedImage, getTasks: () => tasks };
  `, context);
  return { ...context.api, $, saved, bridge: context.window };
}

test('search and status filters combine', () => {
  const app = createApp([
    { id: '1', text: 'قراءة الكتاب', cat: 'work', done: true },
    { id: '2', text: 'قراءة الدرس', cat: 'work', done: false },
    { id: '3', text: 'رياضة', cat: 'work', done: false, priority: true }
  ]);
  app.$('#taskSearch').value = 'قراءة';
  app.$('#taskFilter').value = 'pending';
  app.renderTasks();
  assert.equal(app.$('#taskResultCount').textContent, 'عرض 1 من 3');
  assert.match(app.$('#taskList').children[0].innerHTML, /قراءة الدرس/);
});

test('editing preserves completion and image, and saves without adding a task', async () => {
  const app = createApp([{ id: '1', text: 'قديم', cat: 'work', done: true, image: 'data:image/png;base64,AA' }]);
  app.openTaskEditor('1');
  app.$('#taskInput').value = 'جديد';
  await app.addTask();
  assert.equal(app.getTasks().length, 1);
  assert.equal(app.getTasks()[0].text, 'جديد');
  assert.equal(app.getTasks()[0].done, true);
  assert.equal(app.getTasks()[0].image, 'data:image/png;base64,AA');
  assert.equal(app.saved.length, 1);
});

test('removing an attachment while editing and creating a new task', async () => {
  const app = createApp([{ id: '1', text: 'قديم', cat: 'work', image: 'image' }]);
  app.openTaskEditor('1');
  app.removeTaskAttachedImage();
  await app.addTask();
  assert.equal(app.getTasks()[0].image, undefined);
  app.openTaskEditor();
  app.$('#taskInput').value = 'مهمة أخرى';
  await app.addTask();
  assert.equal(app.getTasks().length, 2);
});

test('study tasks are stored with their category and optional reminder', async () => {
  const app = createApp();
  await app.bridge.namouAddStudyTask('مراجعة الفصل', '16:30', true);
  assert.equal(app.getTasks()[0].cat, 'study');
  assert.equal(app.getTasks()[0].time, '16:30');
  assert.equal(app.getTasks()[0].reminder, true);
  assert.equal(app.saved.length, 1);
});
