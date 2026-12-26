import text,json,random
R=random.Random(5); text.R.seed(11); it=[]
c=R.choice
EXTRA="torch jalao|torch bujhao|batti jalao|batti band karo|light jalao|light band karo|awaz full karo|awaz thori zyada karo|awaz bilkul band karo|gana rok do|gana roko|ruko|bas|bas karo|chup|agla gana chalao|wapis jao|ghar jao|camera kholo|selfie lo|photo khencho|time kya hua hai|kitne baje hain|battery kitni hai|screenshot lo|phone lock karo|bluetooth band karo|wifi on karo|data band karo|hotspot chalao|silent kar do|vibrate par lagao".split('|')
ok=[e for e in EXTRA if all(w in text.W for w in e.split())]; print('missing words',sorted({w for e in EXTRA for w in e.split() if w not in text.W}))
for i in range(3600):
    k=R.random()
    if k<.55: s=c(text.FIX+ok*2)
    elif k<.78: s=c(text.APPS)+' '+c(['kholo','kholo','khol do','chalao','band karo'])
    elif k<.86: s=c(text.MN+text.HR)+' '+c(['minute','minute','ghante','second'])+' '+c(['ka timer lagao','ka timer laga do'])
    else: s=text.cmd()
    it.append(text.three(s))
json.dump(it,open('tiny_items.json','w'),ensure_ascii=False); print(len(it),it[:3])
