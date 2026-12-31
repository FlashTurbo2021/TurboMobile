'use strict';
const $=id=>document.getElementById(id);let csrf='',tab='players',offset=0,busy=false,refreshQueued=false,playerSearch='';
const names={players:'Игроки',phone:'Номера и организации',rules:'Наборы восстановления',ideas:'Идеи',audit:'Журнал действий'};
function notice(text,error=false){$('status').textContent=text;$('status').classList.toggle('error',error)}
function signedIn(user){$('login').hidden=true;$('workspace').hidden=false;$('logout').hidden=false;$('identity').textContent=user}
function signedOut(){$('login').hidden=false;$('workspace').hidden=true;$('logout').hidden=true;$('password').value='';resetPlayerTable();resetIdeas();$('identity').textContent='Защищённый вход';$('title').textContent='Добро пожаловать';csrf=''}
async function api(op,data,query={}){const options={credentials:'same-origin',cache:'no-store',headers:{}};if(data!==undefined){options.method='POST';options.headers={'Content-Type':'application/json','X-CSRF-Token':csrf};options.body=JSON.stringify(data)}const r=await fetch('/admin/api/'+op+'?'+new URLSearchParams(query),options);const result=await r.json();if(!r.ok){if(r.status===401&&op!=='login')signedOut();throw new Error(result.error||'Ошибка запроса')}return result}
function node(tag,text,className){const n=document.createElement(tag);if(text!==undefined)n.textContent=text;if(className)n.className=className;return n}
function date(sec){return new Date(sec*1000).toLocaleString('ru-RU')}
function room(){return $('room').value.trim()}
function selectTab(name){tab=name;for(const key of Object.keys(names))$(key).hidden=key!==name;for(const b of document.querySelectorAll('[data-tab]')){if(b.dataset.tab===name)b.setAttribute('aria-current','page');else b.removeAttribute('aria-current')}$('title').textContent=names[name]}
function globalPlayers(){return $('players-scope').value === 'global'}
async function loadPlayers(){
    const global = globalPlayers();
    const selectedRoom = room();
    const query = global ? {scope:'global', q:playerSearch, offset} : {room:selectedRoom, offset};
    const result = await api('players', undefined, query);
    if(!csrf || tab !== 'players' || global !== globalPlayers() || query.offset !== offset ||
        (global ? query.q !== playerSearch : selectedRoom !== room())) return;

    const suggestions = new Set(global ? [] : result.rows.map(player => player.nick));
    $('contact-players').replaceChildren(...[...suggestions].map(nick => node('option', nick)));
    const body = $('players-body');
    body.replaceChildren();
    for(const player of result.rows){
        const row = node('tr');
        const online = player.current && result.now - player.seen < 15;
        row.append(node('td', player.nick));
        if(global) row.append(node('td', player.room));
        row.append(
            node('td', online ? 'В сети' : player.current ? 'Не в сети' : 'Ранее', online ? 'online' : 'offline'),
            node('td', player.mod_version ?? 'Неизвестна'),
            node('td', date(player.seen))
        );
        const actions = node('td');
        if(!global){
            const contact = node('button', 'В обмен');
            contact.type = 'button';
            contact.onclick = () => {
                const sender = $('contact-sender'), target = $('contact-target');
                if(!sender.value || sender.value === player.nick){
                    sender.value = player.nick;
                    target.focus();
                }else{
                    target.value = player.nick;
                    $('contacts-form').querySelector('button').focus();
                }
            };
            actions.append(contact);
        }
        row.append(actions);
        body.append(row);
    }
    if(!result.rows.length){
        const row = node('tr');
        const message = node('td', global ? 'Игроки не найдены' : 'Пока нет игроков на этом сервере');
        message.colSpan = global ? 6 : 5;
        row.append(message);
        body.append(row);
    }
    $('players-prev').disabled = offset === 0;
    $('players-next').disabled = !result.hasMore;
}
let phonePlayers = [], phoneOrganizations = [];
function phoneOption(value, label){
    const option = node('option', label);
    option.value = value;
    return option;
}
function phonePlayerNumber(){
    const nick = $('phone-player').value;
    $('phone-player-number').value = phonePlayers.find(player => player.nick === nick)?.number ?? '';
}
function phoneOrganization(){
    const org = phoneOrganizations.find(org => org.id === $('phone-org').value);
    $('phone-org-name').value = org?.name ?? '';
    $('phone-org-number').value = org?.number ?? '';
    $('phone-leader').value = org?.leaderNick ?? '';
    $('phone-roster').textContent = org?.members.length ? 'Участники: ' + org.members.join(', ') : '';
}
async function loadPhone(){
    const selectedRoom = room();
    const result = await api('phone', undefined, {room:selectedRoom});
    if(!csrf || tab !== 'phone' || room() !== selectedRoom) return;
    phonePlayers = result.players;
    phoneOrganizations = result.organizations;
    const selectedOrg = $('phone-org').value;
    for(const id of ['phone-player', 'phone-leader']){
        const select = $(id);
        const previous = select.value;
        select.replaceChildren(phoneOption('', 'Выберите игрока'),
            ...phonePlayers.map(player => phoneOption(player.nick, player.nick)));
        if(phonePlayers.some(player => player.nick === previous)) select.value = previous;
    }
    $('phone-org').replaceChildren(phoneOption('', 'Новая организация'),
        ...phoneOrganizations.map(org => phoneOption(org.id, org.name + ' · ' + org.number + ' · ' + org.leaderNick)));
    if(phoneOrganizations.some(org => org.id === selectedOrg)) $('phone-org').value = selectedOrg;
    phonePlayerNumber();
    phoneOrganization();
}
$('phone-player').onchange = phonePlayerNumber;
$('phone-org').onchange = phoneOrganization;
for(const [formId, action] of [['phone-player-form', 'player'], ['phone-org-form', 'organization']]){
    $(formId).onsubmit = async event => {
        event.preventDefault();
        const selectedRoom = room();
        const submit = event.submitter;
        const fields = Object.fromEntries(new FormData(event.currentTarget));
        submit.disabled = true;
        try{
            const result = await api('phone', {...fields, room:selectedRoom, action});
            if(tab === 'phone' && selectedRoom === room()){
                await loadPhone();
                if(action === 'organization' && result.id){
                    $('phone-org').value = result.id;
                    phoneOrganization();
                }
                notice('Сохранено');
            }
        }catch(error){notice(error.message, true)}
        finally{submit.disabled = false}
    };
}
async function loadRooms(){const r=await api('rooms'),selected=room();$('room').replaceChildren(...r.rooms.map(v=>{const o=node('option',v);o.value=v;return o}));if(r.rooms.includes(selected))$('room').value=selected;else if(r.rooms.includes('play.neft.games'))$('room').value='play.neft.games';$('room').disabled=!r.rooms.length}
let ideaPages = [null], ideaNext = null, ideaTopic = null, replyBefore = null, replyNext = null, replyDraftId = null;
function ideaMessage(label, body, className = '') {
    const card = node('article', undefined, 'message idea-message ' + className);
    card.append(node('header', label), node('p', body));
    return card;
}
function resetIdeas() {
    ideaPages = [null];
    ideaNext = null;
    ideaTopic = replyBefore = replyNext = replyDraftId = null;
    $('idea-reply-form').reset();
    $('idea-reply-form').hidden = true;
    for (const id of ['idea-list', 'idea-topic', 'idea-replies']) $(id).replaceChildren();
    $('idea-inbox').hidden = false;
    $('idea-thread').hidden = true;
}
async function loadIdeaThread(topic, before) {
    const session = csrf;
    const query = before === null ? {topic} : {topic, before};
    const result = await api('idea_thread', undefined, query);
    if (csrf !== session || tab !== 'ideas' || topic !== ideaTopic || before !== replyBefore) return;
    drawIdeaThread(result);
}
function drawIdeaThread(result) {
    const idea = result.topic;
    $('idea-topic').replaceChildren(ideaMessage([idea.nick, idea.room, date(idea.at)].join(' · '), idea.body));
    $('idea-replies').replaceChildren(...result.replies.map(reply =>
        ideaMessage((reply.role === 'admin' ? 'Команда TurboMobile' : idea.nick) + ' · ' + date(reply.at),
            reply.body, reply.role === 'admin' ? 'idea-admin-reply' : '')));
    replyNext = result.nextBefore;
    $('idea-older').hidden = replyNext === null;
    $('idea-newest').hidden = replyBefore === null;
    $('idea-reply-form').hidden = false;
}
async function loadIdeas() {
    if (ideaTopic !== null) return loadIdeaThread(ideaTopic, replyBefore);
    const selectedRoom = $('ideas-scope').value === 'room' ? room() : null;
    const before = ideaPages.at(-1), session = csrf;
    const query = {};
    if (selectedRoom) query.room = selectedRoom;
    if (before !== null) query.before = before;
    const {rows, nextBefore} = await api('ideas', undefined, query);
    if (csrf !== session || tab !== 'ideas' || ideaTopic !== null || before !== ideaPages.at(-1)
            || selectedRoom !== ($('ideas-scope').value === 'room' ? room() : null)) return;
    const cards = rows.map(idea => {
        const card = ideaMessage([idea.nick, idea.room, date(idea.at)].join(' · '), idea.body);
        const open = node('button', idea.replyCount ? 'Обсуждение · ' + idea.replyCount : 'Открыть обсуждение');
        open.type = 'button';
        open.onclick = () => {
            ideaTopic = idea.id;
            replyBefore = replyNext = replyDraftId = null;
            $('idea-reply-form').reset();
            $('idea-reply-form').hidden = true;
            $('idea-replies').replaceChildren();
            $('idea-topic').replaceChildren(ideaMessage([idea.nick, idea.room, date(idea.at)].join(' · '), idea.body));
            $('idea-newest').hidden = $('idea-older').hidden = true;
            $('idea-inbox').hidden = true;
            $('idea-thread').hidden = false;
            $('idea-back').focus();
            refresh();
        };
        card.append(open);
        return card;
    });
    $('idea-list').replaceChildren(...(cards.length ? cards : [node('p', 'Предложений пока нет')]));
    ideaNext = nextBefore;
    $('ideas-prev').disabled = ideaPages.length <= 1;
    $('ideas-next').disabled = ideaNext === null;
}
$('ideas-scope').onchange = () => { ideaPages = [null]; refresh(); };
$('ideas-prev').onclick = () => { if (ideaPages.length > 1) ideaPages.pop(); refresh(); };
$('ideas-next').onclick = () => { if (ideaNext !== null) ideaPages.push(ideaNext); refresh(); };
$('idea-back').onclick = () => {
    ideaTopic = null;
    $('idea-thread').hidden = true;
    $('idea-inbox').hidden = false;
    $('ideas-scope').focus();
    refresh();
};
$('idea-older').onclick = () => { if (replyNext !== null) replyBefore = replyNext; refresh(); };
$('idea-newest').onclick = () => { replyBefore = null; refresh(); };
$('idea-body').oninput = () => { replyDraftId = null; };
$('idea-reply-form').onsubmit = async event => {
    event.preventDefault();
    const topic = ideaTopic, session = csrf, field = $('idea-body'), button = event.submitter;
    const body = field.value.trim();
    if (!body || topic === null) return;
    const id = replyDraftId ??= crypto.randomUUID();
    button.disabled = true;
    try {
        const result = await api('idea_thread', {topic, id, body});
        if (csrf !== session || ideaTopic !== topic) return;
        if (id === replyDraftId) { field.value = ''; replyDraftId = null; }
        replyBefore = null;
        drawIdeaThread(result);
        notice('Ответ отправлен');
    } catch (error) {
        if (ideaTopic === topic) notice(error.message, true);
    } finally { button.disabled = false; }
};
async function refresh(){
    if(!csrf) return;
    if(busy){refreshQueued=true;return}
    busy=true;
    try{
        notice('');
        await loadRooms();
        if(tab==='players') await loadPlayers();
        if(tab==='phone') await loadPhone();
        if(tab==='ideas') await loadIdeas();
        if(tab==='rules'){
            const {rules} = await api('rules', undefined, {room: room()});
            $('rule-json').value = JSON.stringify(rules, null, 2);
        }
        if(tab==='audit'){
            const {rows} = await api('audit');
            $('audit-list').replaceChildren(...rows.map(entry => node('div',
                [date(entry.at), entry.operator, entry.action, entry.room].filter(Boolean).join(' · '))));
        }
        $('updated').textContent='Обновлено '+new Date().toLocaleTimeString('ru-RU');
    }catch(error){notice(error.message,true)}
    finally{
        busy=false;
        if(refreshQueued){refreshQueued=false;refresh()}
    }
}
$('login-form').onsubmit=async e=>{e.preventDefault();const b=e.submitter;b.disabled=true;try{const r=await api('login',{user:$('user').value,password:$('password').value});csrf=r.csrf;$('password').value='';signedIn(r.user);selectTab('players');await refresh()}catch(err){notice(err.message,true)}finally{b.disabled=false}};
$('logout').onclick=async()=>{try{await api('logout',{});signedOut();notice('Вы вышли')}catch(e){notice(e.message,true)}};
for(const b of document.querySelectorAll('[data-tab]'))b.onclick=()=>{selectTab(b.dataset.tab);refresh()};
$('room').onchange=()=>{if(!globalPlayers())offset=0;if($('ideas-scope').value==='room')ideaPages=[null];$('contacts-form').reset();$('phone-player-form').reset();$('phone-org-form').reset();refresh()};
function resetPlayerTable(){
    offset=0;
    $('players-body').replaceChildren();
    $('players-prev').disabled=true;
    $('players-next').disabled=true;
}
$('players-scope').onchange=()=>{
    const global=globalPlayers();
    for(const id of ['player-search-label','player-search-submit','player-server-column']) $(id).hidden=!global;
    $('contacts-form').hidden=global;
    resetPlayerTable();
    refresh();
};
$('players-filter').onsubmit=e=>{
    e.preventDefault();
    playerSearch=$('player-search').value.trim();
    resetPlayerTable();
    refresh();
};$('refresh').onclick=()=>{refresh()};$('players-prev').onclick=()=>{offset=Math.max(0,offset-100);refresh()};$('players-next').onclick=()=>{offset+=100;refresh()};
$('rules-form').onsubmit=async e=>{e.preventDefault();try{await api('rules',{room:room(),rules:JSON.parse($('rule-json').value)});notice('Правила сохранены. Клиенты получат их при следующем обновлении.')}catch(err){notice(err.message,true)}};
(async()=>{try{const r=await api('session');csrf=r.csrf;signedIn(r.user);selectTab('players');await refresh()}catch{signedOut()}})();
setInterval(()=>{if(!document.hidden&&csrf&&(tab==='players'||tab==='ideas'&&ideaPages.length===1&&replyBefore===null))refresh()},7000);

$('contacts-form').onsubmit=async e=>{
    e.preventDefault();
    const form=e.currentTarget, buttons=[...form.querySelectorAll('button')];
    const mode=e.submitter?.value||'request';
    const sender=$('contact-sender').value.trim(),target=$('contact-target').value.trim();
    if(sender===target){notice('Выберите двух разных игроков',true);return}
    buttons.forEach(b=>b.disabled=true);
    try{
        await api('contacts',{room:room(),mode,sender,target});
        notice(mode==='add'?'Контакты добавлены обоим игрокам':'Запрос обмена отправлен');
    }catch(error){notice(error.message,true)}
    finally{buttons.forEach(b=>b.disabled=false)}
};
