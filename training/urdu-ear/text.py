import random,re,json
def rd(f):
    o={}
    for l in open('/home/claude/best/'+f):
        w=l.strip().split(' '); r=w[0]; d=w[1]; rest=w[2:]
        lab=d
        if rest and re.fullmatch('[a-z]+',rest[-1]): lab=rest[-1]; rest=rest[:-1]
        o[r]=(d,' '.join(rest),lab)
    return o
L=rd('lex.txt'); N=rd('names.txt')
nums="ek:एक:ایک do:दो:دو teen:तीन:تین chaar:चार:چار paanch:पाँच:پانچ chay:छह:چھ saat:सात:سات aath:आठ:آٹھ nau:नौ:نو das:दस:دس gyarah:ग्यारह:گیارہ barah:बारह:بارہ pandrah:पंद्रह:پندرہ bees:बीस:بیس pachees:पच्चीस:پچیس tees:तीस:تیس chalees:चालीस:چالیس pentalees:पैंतालीस:پینتالیس pachaas:पचास:پچاس saath:साठ:ساٹھ sau:सौ:سو hazar:हज़ार:ہزار".split()
M={a:(b,c,b) for a,b,c in (x.split(':') for x in nums)}
W={**N,**L,**M}
HR="ek do teen chaar paanch chay saat aath nau das gyarah barah".split(); MN="ek do teen paanch das pandrah bees pachees tees chalees pentalees pachaas".split()
APPS="whatsapp instagram facebook youtube snapchat tiktok telegram messenger chrome gmail maps camera gallery calculator settings spotify daraz easypaisa jazzcash capcut pubg netflix calendar clock contacts notes playstore linkedin github discord".split()
CITY="karachi lahore islamabad peshawar multan quetta faisalabad rawalpindi mardan swat abbottabad dubai london".split()
PL="ghar university hospital airport pharmacy bank masjid gym office".split()+CITY[:11]
FIX="""torch on karo|torch on kar do|torch jalao|torch jala do|torch band karo|torch band kar do|torch off karo|light jalao|light on karo|light band karo|light band kar do|light bujha do|flashlight on karo|flashlight band karo
time kya hua hai|time kya hai|kitne baje hain|time batao|waqt batao|aaj kya tareekh hai|aaj kaun sa din hai|aaj date kya hai|battery kitni hai|battery kitni bachi hai|battery kitni reh gayi hai|charging kitni hai
mausam kaisa hai|aaj mausam kaisa hai|kal mausam kaisa hoga|mausam batao|aaj barish hogi
awaz kam karo|awaz kam kar do|awaz thori kam karo|awaz zyada karo|awaz barhao|awaz barha do|awaz tez karo|awaz ahista karo|awaz band karo|volume kam karo|volume zyada karo|volume barhao|volume band karo
gana chalao|gana chala do|gana lagao|gaane chalao|music chalao|music lagao|gana band karo|gana band kar do|gana roko|music band karo|music band kar do|agla gana|agla gana lagao|agla gana chalao|pichla gana|pichla gana lagao|gana dobara chalao
wifi on karo|wifi band karo|wifi off karo|wifi chalao|wifi on kar do|bluetooth on karo|bluetooth band karo|bluetooth off kar do|mobile data on karo|mobile data band karo|data on karo|data band karo|internet band karo|internet chalao|hotspot on karo|hotspot band karo
phone lock karo|phone lock kar do|screen lock karo|screenshot lo|screenshot le lo|notifications parho|notification parho|notifications sunao|meri notifications parho|message parho|messages parho|mere message parho|whatsapp message parho|whatsapp ke message parho|kiske message aaye hain|jawab do|reply karo|jawab de do
phone silent karo|phone silent kar do|phone silent par lagao|phone vibrate par lagao|silent hatao|phone normal karo|brightness kam karo|brightness zyada karo|brightness barhao|roshni kam karo|roshni zyada karo|roshni barhao
photo lo|photo khencho|tasveer lo|tasveer khencho|selfie lo|ghar jao|wapis jao|peeche jao|mere notes parho|notes sunao|mere reminder batao|agla alarm kab hai|alarm band karo|alarm cancel karo|timer band karo|chup ho jao|bas karo|shukriya|bohat shukriya|theek hai|haan|nahi|haan bhej do|nahi rehne do|good morning|good night|agli class kab hai|meri agli class kab hai|kal meri kaunsi class hai|aaj meri kitni class hai|agla quiz kab hai|call band karo|phone uthao|internet on kar do""".replace('\n','|').split('|')
FIX=[f for f in FIX if all(w in W or w in('sa','hogi','aaye','rehne','uthao') for w in f.split())]
W.update({'sa':('सा','سا','सा'),'hogi':('होगी','ہوگی','होगी'),'aaye':('आए','آئے','आए'),'rehne':('रहने','رہنے','रहने'),'uthao':('उठाओ','اٹھاؤ','उठाओ')})
MSG="""main raaste mein hoon|main late ho jaunga|main ghar pohanch gaya hoon|kahan ho tum|kab aa rahe ho|kal class nahi hai|mujhe call karo|main busy hoon|baat karni hai|khana kha liya|jaldi aa jao|main aa raha hoon|assignment bhej do|quiz kab hai|theek hai|ok|shukriya|kya kar rahe ho|aaj nahi aa raha|kal milte hain|main class mein hoon|notes bhej do|phone nahi utha raha|paper kaisa hua|number bhej do|file bhej do|doodh le aana|main ghar ja raha hoon|abhi thori der mein|meeting hai|sorry late ho gaya|good morning|good night|main bank mein hoon|paise bhej do|main office mein hoon|wo aa gaya hai|yeh acha hai|kuch nahi hua|sab theek hai|kal university jana hai""".replace('\n','|').split('|')
W.update({'jaunga':('जाऊँगा','جاؤں گا','जाऊँगा'),'milte':('मिलते','ملتے','मिलते'),'aana':('आना','آنا','आना'),'ja':('जा','جا','जा'),'paise':('पैसे','پیسے','पैसे')})
TASK="""doodh lena hai|chai leni hai|bill jama karna hai|assignment bhejni hai|fees jama karani hai|gym jana hai|dawai leni hai|ammi ko call karna hai|quiz hai|paper hai|project ka kaam karna hai|bijli ka bill dena hai|meeting hai|class hai|khana khana hai|pani lena hai|file bhejni hai|bank jana hai""".replace('\n','|').split('|')
R=random.Random(7); c=R.choice
def name():
    n=c(list(N)); 
    if n in('khan','shah','raza','musharaf'): n=c(['ali','imran','ahmed','sir usama','bilal'])+' '+n
    elif R.random()<.12: n+=' '+c(['khan','bhai','shah','baji','ahmed'])
    elif R.random()<.05: n='sir '+n
    return n
def tm():
    p=c(['subah','dopehar','shaam','raat','','subah','raat']); f=c(['','','','','sarhe','sawa','paune']); d=c(['','','','kal','aaj'])
    return ' '.join(x for x in (d,p,f,c(HR),'baje') if x)
WAKE=0
HARD=0
def cmd():
    k=R.random()
    if HARD and R.random()<HARD: k=R.choice([.3,.35,.46,.55,.62,.65,.68,.91,.92,.94])
    if k<.26: s=c(FIX)
    elif k<.44: s=name()+' ko '+c(['call karo','call karo','phone karo','call kar do','phone kar do','call lagao','phone milao','whatsapp par call karo','whatsapp call karo','whatsapp par call lagao','video call karo','whatsapp par video call karo'])
    elif k<.50: s=name()+' ko '+c(['message karo','message bhejo','whatsapp karo','whatsapp par message karo','whatsapp message bhejo','sms karo','message kar do'])
    elif k<.60: s=name()+' ko '+c(['message karo ke','message bhejo ke','whatsapp karo ke','whatsapp par message karo ke','jawab do ke','bata do ke'])+' '+c(MSG)
    elif k<.70: s=c(APPS)+' '+c(['kholo','kholo','khol do','chalao','band karo','on karo'])
    elif k<.79: s=tm()+' '+c(['ka alarm lagao','ka alarm laga do','par alarm lagao','utha dena','jaga dena','ka alarm set karo'][:5])
    elif k<.84: s=c(MN+HR)+' '+c(['minute','minute','minute','ghante','second'])+' '+c(['ka timer lagao','ka timer laga do'])
    elif k<.90: s=c([tm(),tm(),c(['kal','aaj raat','aaj']),c(MN)+' minute baad'])+' '+c(['yaad dilana ke','yaad dila dena ke','mujhe yaad dilana ke'])+' '+c(TASK)
    elif k<.93: s=c([c(CITY)+' ka mausam '+c(['kaisa hai','batao']),c(CITY)+' mein '+c(['kitne baje hain','time kya hua hai'])])
    elif k<.95: s=c(PL)+' ka rasta '+c(['batao','dikhao'])
    elif k<.97: s=c(['note likho','note likh lo','kharcha likho'])+' '+c([c(TASK),c(HR)+' '+c(['sau','hazar'])+' '+c(['petrol','chai','khana','doodh'])])
    else: s=c(MSG)
    if R.random()<.14: s=c(['yaar','bhai','zara','jaldi se','acha','please'])+' '+s
    if R.random()<.10: s+=' '+c(['yaar','bhai','please','na','abhi'])
    if WAKE and R.random()<WAKE: s='skyla '+s
    return s
W['skyla']=('स्काइला','سکائلا','स्काइला')
W['baad']=('बाद','بعد','बाद')
def three(s): 
    w=[W[x] for x in s.split()]; return ' '.join(x[0] for x in w),' '.join(x[1] for x in w),' '.join(x[2] for x in w)
if __name__=='__main__':
    S=set()
    while len(S)<30000: S.add(cmd())
    S|=set(FIX); print(len(S)); 
    for s in random.Random(1).sample(sorted(S),12): print(s,'|',*three(s),sep=' | ')
    for s in S: three(s)
