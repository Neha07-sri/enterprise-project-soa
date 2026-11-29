import React, { useState, useEffect } from 'react';
import api from '../services/api';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { 
  FileCheck2, 
  Plus, 
  ExternalLink, 
  Filter, 
  Search, 
  CheckCircle2, 
  Clock, 
  GitMerge, 
  Calendar, 
  XCircle, 
  ArrowRight, 
  User, 
  Briefcase, 
  X, 
  FileText, 
  Star, 
  Phone, 
  Mail, 
  MapPin, 
  Layers, 
  ChevronRight,
  ShieldAlert
} from 'lucide-react';
import { Link } from 'react-router-dom';

const STAGES = [
  'APPLIED',
  'SCREENING',
  'SHORTLISTED',
  'INTERVIEW',
  'SELECTED',
  'OFFER',
  'HIRED',
  'REJECTED',
  'ON_HOLD'
];

const computeMatchScore = (cand, job) => {
  if (!cand || !job) return 85;
  const candSkills = String(cand.skills || '').toLowerCase().split(',').map(s => s.trim()).filter(Boolean);
  const reqSkills = String(job.requiredSkills || '').toLowerCase().split(',').map(s => s.trim()).filter(Boolean);
  if (reqSkills.length === 0) return 85;
  const matched = reqSkills.filter(rs => candSkills.some(cs => cs.includes(rs) || rs.includes(cs))).length;
  return Math.min(98, Math.max(60, Math.round(65 + (matched / reqSkills.length) * 33)));
};

const Applications = () => {
  const { user } = useAuth();
  const role = user?.role || 'RECRUITER';
  const isHrOrAdmin = role === 'HR' || role === 'HR_MANAGER' || role === 'ADMIN';
  const toast = useToast();

  const [applications, setApplications] = useState([]);
  const [candidates, setCandidates] = useState([]);
  const [jobs, setJobs] = useState([]);
  const [interviews, setInterviews] = useState([]);
  const [recruiters, setRecruiters] = useState([]);
  const [interviewers, setInterviewers] = useState([]);
  const [pipeline, setPipeline] = useState([]);
  const [loading, setLoading] = useState(true);

  // Filters
  const [searchQuery, setSearchQuery] = useState('');
  const [statusFilter, setStatusFilter] = useState('');
  const [jobFilter, setJobFilter] = useState('');

  // Selected Application Workspace Modal/Drawer
  const [workspaceApp, setWorkspaceApp] = useState(null);
  const [workspaceCandidate, setWorkspaceCandidate] = useState(null);
  const [workspaceInterviews, setWorkspaceInterviews] = useState([]);
  const [rejectReasonInput, setRejectReasonInput] = useState('');
  const [showRejectPrompt, setShowRejectPrompt] = useState(false);

  // Inline Interview Scheduling Modal State
  const [scheduleTargetApp, setScheduleTargetApp] = useState(null);
  const [scheduling, setScheduling] = useState(false);
  const [scheduleForm, setScheduleForm] = useState({
    interviewerId: '',
    date: new Date(Date.now() + 86400000).toISOString().split('T')[0],
    time: '10:00',
    durationMinutes: 60,
    round: 'Technical Round',
    mode: 'Online',
    meetingLink: 'https://meet.company.com/interview-room',
    notes: ''
  });

  // Create Application Modal State
  const [showApplyModal, setShowApplyModal] = useState(false);
  const [selectedCandidateId, setSelectedCandidateId] = useState('');
  const [selectedJobId, setSelectedJobId] = useState('');
  const [coverLetter, setCoverLetter] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const fetchApplicationsData = async () => {
    setLoading(true);
    try {
      const [appRes, candRes, jobRes, intvRes, pipeRes, recRes, intvUserRes] = await Promise.allSettled([
        api.get('/applications'),
        api.get('/candidates'),
        api.get('/jobs'),
        api.get('/interviews'),
        api.get('/pipeline'),
        api.get('/auth/users/recruiters'),
        api.get('/auth/users/interviewers')
      ]);

      const aData = appRes.status === 'fulfilled' && Array.isArray(appRes.value.data) ? appRes.value.data : [];
      aData.sort((a, b) => (b.id || 0) - (a.id || 0));
      setApplications(aData);
      setCandidates(candRes.status === 'fulfilled' && Array.isArray(candRes.value.data) ? candRes.value.data : []);
      setJobs(jobRes.status === 'fulfilled' && Array.isArray(jobRes.value.data) ? jobRes.value.data : []);
      const iData = intvRes.status === 'fulfilled' && Array.isArray(intvRes.value.data) ? intvRes.value.data : [];
      iData.sort((a, b) => (b.id || 0) - (a.id || 0));
      setInterviews(iData);
      setPipeline(pipeRes.status === 'fulfilled' && Array.isArray(pipeRes.value.data) ? pipeRes.value.data : []);
      setRecruiters(recRes.status === 'fulfilled' && Array.isArray(recRes.value.data) ? recRes.value.data : []);
      setInterviewers(intvUserRes.status === 'fulfilled' && Array.isArray(intvUserRes.value.data) ? intvUserRes.value.data : []);
    } catch (err) {
      toast.error('Failed to load recruitment applications.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    fetchApplicationsData();
  }, [user]);

  // Handle stage change with synchronized backend pipeline + notification updates
  const handleStageChange = async (app, newStatus, rejectionReason = null) => {
    try {
      const payload = { status: newStatus };
      if (rejectionReason) {
        payload.rejectionReason = rejectionReason;
        payload.notes = rejectionReason;
      }
      const res = await api.patch(`/applications/${app.id}/status`, payload);
      try {
        await api.patch(`/candidates/${app.candidateId}/status`, { status: newStatus });
      } catch (e) {}

      toast.success(`Application APP-${app.id} moved to ${newStatus}`);

      if (workspaceApp && workspaceApp.id === app.id) {
        setWorkspaceApp(res.data || { ...workspaceApp, status: newStatus, rejectionReason });
      }
      setShowRejectPrompt(false);
      setRejectReasonInput('');
      await fetchApplicationsData();
    } catch (err) {
      toast.error(err.response?.data?.message || 'Failed to update application stage.');
    }
  };

  const handleAssignRecruiter = async (app, recruiterIdStr) => {
    const rec = recruiters.find(r => String(r.id) === String(recruiterIdStr));
    if (!rec) return;
    try {
      const res = await api.patch(`/applications/${app.id}/assign`, {
        recruiterId: rec.id,
        recruiterName: rec.name
      });
      toast.success(`Assigned ${rec.name} to APP-${app.id}`);
      if (workspaceApp && workspaceApp.id === app.id) {
        setWorkspaceApp(res.data || { ...workspaceApp, recruiterId: rec.id, recruiterName: rec.name });
      }
      await fetchApplicationsData();
    } catch (err) {
      toast.error(err.response?.data?.message || 'Failed to assign recruiter.');
    }
  };

  const handleOpenScheduleModal = (app) => {
    setScheduleTargetApp(app);
    setScheduleForm({
      interviewerId: interviewers.length > 0 ? String(interviewers[0].id) : '',
      date: new Date(Date.now() + 86400000).toISOString().split('T')[0],
      time: '10:00',
      durationMinutes: 60,
      round: 'Technical Round',
      mode: 'Online',
      meetingLink: `https://meet.company.com/app-${app.id}`,
      notes: ''
    });
  };

  const handleScheduleInterviewSubmit = async (e) => {
    e.preventDefault();
    if (!scheduleTargetApp) return;
    if (!scheduleForm.interviewerId) {
      toast.error('Please select an active Interviewer.');
      return;
    }

    const selectedInterviewer = interviewers.find(u => String(u.id) === String(scheduleForm.interviewerId));
    if (!selectedInterviewer) {
      toast.error('Selected interviewer not found.');
      return;
    }

    setScheduling(true);
    try {
      const isoTime = scheduleForm.time.length === 5 ? `${scheduleForm.time}:00` : scheduleForm.time;
      const roundLabel = scheduleForm.mode === 'In-Office' ? `${scheduleForm.round} (In-Office)` : scheduleForm.round;
      await api.post('/interviews', {
        applicationId: scheduleTargetApp.id,
        candidateId: scheduleTargetApp.candidateId,
        candidateName: scheduleTargetApp.candidateName,
        candidateEmail: scheduleTargetApp.candidateEmail,
        jobId: scheduleTargetApp.jobId,
        jobTitle: scheduleTargetApp.jobTitle,
        interviewerId: Number(selectedInterviewer.id),
        interviewerName: selectedInterviewer.name,
        interviewerEmail: selectedInterviewer.email,
        scheduledTime: `${scheduleForm.date}T${isoTime}`,
        durationMinutes: Number(scheduleForm.durationMinutes) || 60,
        interviewType: roundLabel,
        meetingLink: scheduleForm.mode === 'Online' ? (scheduleForm.meetingLink || 'https://meet.company.com/interview-room') : 'In-Office Interview Room',
        notes: `[${scheduleForm.mode}] ${scheduleForm.notes || 'Scheduled from Applications workspace'}`.trim(),
        status: 'SCHEDULED'
      });

      try {
        await api.patch(`/candidates/${scheduleTargetApp.candidateId}/status`, { status: 'INTERVIEW' });
      } catch (e) {}

      toast.success(`Interview scheduled for ${scheduleTargetApp.candidateName} with ${selectedInterviewer.name}!`);
      setScheduleTargetApp(null);
      await fetchApplicationsData();
    } catch (err) {
      toast.error(err.response?.data?.message || 'Failed to schedule interview.');
    } finally {
      setScheduling(false);
    }
  };

  // Open Workspace for an Application
  const handleOpenWorkspace = async (app) => {
    setWorkspaceApp(app);
    // Find candidate details
    const cand = candidates.find(c => String(c.id) === String(app.candidateId));
    if (cand) {
      setWorkspaceCandidate(cand);
    } else {
      try {
        const cRes = await api.get(`/candidates/${app.candidateId}`);
        setWorkspaceCandidate(cRes.data);
      } catch (e) {
        setWorkspaceCandidate(null);
      }
    }

    // Find candidate / application interviews (prefer applicationId match, fallback to candidateId)
    const appIntvs = interviews.filter(
      i => String(i.applicationId) === String(app.id) || String(i.candidateId) === String(app.candidateId)
    );
    setWorkspaceInterviews(appIntvs);
  };

  // Create Application submit handler
  const handleCreateApplication = async (e) => {
    e.preventDefault();
    if (!selectedCandidateId || !selectedJobId) return;

    setSubmitting(true);
    const cand = candidates.find(c => String(c.id) === String(selectedCandidateId));
    const job = jobs.find(j => String(j.id) === String(selectedJobId));

    try {
      const appRes = await api.post('/applications', {
        candidateId: Number(selectedCandidateId),
        candidateName: cand ? (cand.fullName || cand.name) : 'Candidate',
        candidateEmail: cand ? cand.email : '',
        jobId: Number(selectedJobId),
        jobTitle: job ? job.title : 'Job Requisition',
        department: job ? job.department : 'Engineering',
        status: 'APPLIED',
        recruiterId: user?.id || 3,
        recruiterName: user?.name || 'Lead Recruiter',
        coverLetter: coverLetter || 'Application submitted via TalentFlow.',
        matchScore: computeMatchScore(cand, job)
      });

      const savedApp = appRes.data;
      toast.success(`Application created successfully! APP-${savedApp.id}`);
      setShowApplyModal(false);
      setSelectedCandidateId('');
      setSelectedJobId('');
      setCoverLetter('');
      fetchApplicationsData();
    } catch (err) {
      if (err.response?.status === 409) {
        toast.warning(err.response?.data?.message || 'Candidate has already applied for this job requisition.');
      } else {
        toast.error(err.response?.data?.message || 'Failed to submit application.');
      }
    } finally {
      setSubmitting(false);
    }
  };

  const filteredApps = applications.filter(app => {
    if (statusFilter && app.status !== statusFilter) return false;
    if (jobFilter && String(app.jobId) !== String(jobFilter)) return false;
    if (searchQuery) {
      const q = searchQuery.toLowerCase();
      const matchName = app.candidateName && app.candidateName.toLowerCase().includes(q);
      const matchTitle = app.jobTitle && app.jobTitle.toLowerCase().includes(q);
      const matchId = String(app.id) === q.replace(/\D/g, '');
      if (!matchName && !matchTitle && !matchId) return false;
    }
    return true;
  });

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex flex-col sm:flex-row justify-between items-start sm:items-center gap-3">
        <div>
          <h1 className="text-xl font-bold text-slate-100 flex items-center space-x-2">
            <FileCheck2 className="w-5 h-5 text-cyan-400" />
            <span>Applications Management Workspace</span>
          </h1>
          <p className="text-xs text-slate-400 mt-1">
            Enterprise candidate pipeline tracking, stage transitions, and evaluation review.
          </p>
        </div>

        {role !== 'INTERVIEWER' && (
          <button
            onClick={() => setShowApplyModal(true)}
            className="px-4 py-2 bg-gradient-to-r from-cyan-600 to-blue-600 hover:from-cyan-500 hover:to-blue-500 text-white font-bold rounded-xl text-xs transition-all shadow-md shadow-cyan-600/20 flex items-center space-x-1.5"
          >
            <Plus className="w-3.5 h-3.5" />
            <span>Create Application</span>
          </button>
        )}
      </div>

      {/* Filter Toolbar */}
      <div className="bg-slate-900 border border-slate-800 rounded-2xl p-4 flex flex-col md:flex-row justify-between items-start md:items-center gap-3 shadow-lg">
        <div className="flex flex-wrap items-center gap-3 text-xs w-full md:w-auto">
          {/* Search */}
          <div className="relative w-full sm:w-60">
            <Search className="w-3.5 h-3.5 absolute left-3 top-1/2 -translate-y-1/2 text-slate-400" />
            <input
              type="text"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder="Search candidate, job, APP-ID..."
              className="w-full bg-slate-950 border border-slate-800 rounded-xl pl-8 pr-3 py-1.5 text-xs text-slate-100 focus:outline-none focus:border-cyan-500"
            />
          </div>

          {/* Status Filter */}
          <select
            value={statusFilter}
            onChange={(e) => setStatusFilter(e.target.value)}
            className="bg-slate-950 border border-slate-800 rounded-xl px-3 py-1.5 text-xs text-slate-100 focus:outline-none focus:border-cyan-500"
          >
            <option value="">All Stages</option>
            {STAGES.map(s => (
              <option key={s} value={s}>{s}</option>
            ))}
          </select>

          {/* Job Filter */}
          <select
            value={jobFilter}
            onChange={(e) => setJobFilter(e.target.value)}
            className="bg-slate-950 border border-slate-800 rounded-xl px-3 py-1.5 text-xs text-slate-100 focus:outline-none focus:border-cyan-500"
          >
            <option value="">All Requisitions</option>
            {jobs.map(j => (
              <option key={j.id} value={j.id}>{j.title}</option>
            ))}
          </select>

          {(searchQuery || statusFilter || jobFilter) && (
            <button
              onClick={() => {
                setSearchQuery('');
                setStatusFilter('');
                setJobFilter('');
              }}
              className="text-[11px] text-cyan-400 hover:underline font-semibold"
            >
              Reset
            </button>
          )}
        </div>

        <div className="text-xs text-slate-400 font-mono shrink-0">
          Total Candidates: <strong className="text-cyan-400">{filteredApps.length}</strong>
        </div>
      </div>

      {/* Main Enterprise Application Table */}
      <div className="bg-slate-900 border border-slate-800 rounded-2xl overflow-hidden shadow-2xl">
        <div className="overflow-x-auto">
          <table className="w-full text-left text-xs">
            <thead className="bg-slate-950 text-slate-400 border-b border-slate-800 uppercase text-[10px] tracking-wider font-semibold">
              <tr>
                <th className="py-3.5 px-4">Application ID</th>
                <th className="py-3.5 px-4">Candidate</th>
                <th className="py-3.5 px-4">Job Requisition</th>
                <th className="py-3.5 px-4">Applied Date</th>
                <th className="py-3.5 px-4">Current Stage</th>
                <th className="py-3.5 px-4">Recruiter</th>
                <th className="py-3.5 px-4">Match Score</th>
                <th className="py-3.5 px-4 text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-800/80 text-slate-200">
              {loading ? (
                <tr>
                  <td colSpan="8" className="py-12 text-center text-slate-500">Loading enterprise applications...</td>
                </tr>
              ) : filteredApps.length === 0 ? (
                <tr>
                  <td colSpan="8" className="py-12 text-center text-slate-500">
                    No application records found matching criteria.
                  </td>
                </tr>
              ) : (
                filteredApps.map((app) => {
                  const matchingIntv = interviews.find(i => String(i.applicationId) === String(app.id))
                    || interviews.find(i => String(i.candidateId) === String(app.candidateId));

                  return (
                    <tr key={app.id} className="hover:bg-slate-800/40 transition-colors">
                      <td className="py-3.5 px-4 font-mono text-cyan-400 font-bold">
                        APP-{app.id}
                      </td>
                      <td className="py-3.5 px-4 font-bold text-slate-100">
                        <button
                          onClick={() => handleOpenWorkspace(app)}
                          className="hover:text-cyan-400 transition-colors text-left"
                        >
                          {app.candidateName}
                        </button>
                        {matchingIntv && (
                          <div className="text-[10px] text-amber-300 font-normal mt-0.5">
                            Intv: {matchingIntv.status}
                            {matchingIntv.rating ? ` • ★ ${matchingIntv.rating}/5` : ''}
                          </div>
                        )}
                      </td>
                      <td className="py-3.5 px-4 text-slate-300">
                        <div>{app.jobTitle}</div>
                        <div className="text-[10px] text-slate-500">{app.department || 'Engineering'}</div>
                      </td>
                      <td className="py-3.5 px-4 text-[11px] text-slate-400 font-mono">
                        {app.appliedDate ? new Date(app.appliedDate).toLocaleDateString() : 'Recent'}
                      </td>
                      <td className="py-3.5 px-4">
                        <span className={`px-2.5 py-1 rounded text-[10px] font-bold border uppercase ${
                          app.status === 'SELECTED' ? 'bg-emerald-950 text-emerald-400 border-emerald-800' :
                          app.status === 'SHORTLISTED' ? 'bg-indigo-950 text-indigo-400 border-indigo-800' :
                          app.status === 'INTERVIEW' ? 'bg-amber-950 text-amber-400 border-amber-800' :
                          app.status === 'REJECTED' ? 'bg-rose-950 text-rose-400 border-rose-800' :
                          'bg-slate-950 text-slate-300 border-slate-700'
                        }`}>
                          {app.status}
                        </span>
                      </td>
                      <td className="py-3.5 px-4 text-[11px] text-slate-400">
                        {app.recruiterName || 'Lead Recruiter'}
                      </td>
                      <td className="py-3.5 px-4 font-mono font-bold text-cyan-400">
                        {app.matchScore || 88}%
                      </td>
                      <td className="py-3.5 px-4 text-right">
                        <div className="flex items-center justify-end space-x-1.5">
                          <button
                            onClick={() => handleOpenWorkspace(app)}
                            className="px-2.5 py-1 bg-slate-800 hover:bg-slate-700 text-slate-200 text-xs rounded-lg transition-colors border border-slate-700 font-semibold"
                          >
                            Workspace
                          </button>

                          {/* Quick Stage & Interview Scheduling buttons for Recruiter / HR */}
                          {role !== 'INTERVIEWER' && (
                            <>
                              <button
                                onClick={() => handleOpenScheduleModal(app)}
                                className="px-2.5 py-1 bg-amber-500/15 hover:bg-amber-500/25 text-amber-300 border border-amber-500/30 rounded-lg text-[10px] font-bold flex items-center space-x-1"
                                title="Schedule Interview for Candidate"
                              >
                                <Calendar className="w-3 h-3" />
                                <span>Schedule Interview</span>
                              </button>
                              {app.status === 'APPLIED' && (
                                <button
                                  onClick={() => handleStageChange(app, 'SCREENING')}
                                  className="px-2 py-1 bg-blue-500/10 hover:bg-blue-500/20 text-blue-400 border border-blue-500/30 rounded-lg text-[10px] font-bold"
                                  title="Move to Screening"
                                >
                                  Screen
                                </button>
                              )}
                              {app.status === 'SCREENING' && (
                                <button
                                  onClick={() => handleStageChange(app, 'SHORTLISTED')}
                                  className="px-2 py-1 bg-purple-500/10 hover:bg-purple-500/20 text-purple-400 border border-purple-500/30 rounded-lg text-[10px] font-bold"
                                  title="Shortlist Candidate"
                                >
                                  Shortlist
                                </button>
                              )}
                              {isHrOrAdmin && ['SHORTLISTED', 'INTERVIEW', 'SELECTED'].includes(app.status) && (
                                <button
                                  onClick={() => handleStageChange(app, 'OFFER')}
                                  className="px-2 py-1 bg-cyan-500/10 hover:bg-cyan-500/20 text-cyan-300 border border-cyan-500/30 rounded-lg text-[10px] font-bold"
                                  title="Approve Offer"
                                >
                                  Offer
                                </button>
                              )}
                              {isHrOrAdmin && app.status !== 'HIRED' && app.status !== 'REJECTED' && (
                                <button
                                  onClick={() => handleStageChange(app, 'HIRED')}
                                  className="px-2 py-1 bg-emerald-500/10 hover:bg-emerald-500/20 text-emerald-400 border border-emerald-500/30 rounded-lg text-[10px] font-bold"
                                  title="Mark Hired"
                                >
                                  Hire
                                </button>
                              )}
                            </>
                          )}
                        </div>
                      </td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </div>
      </div>

      {/* MODAL: APPLICATION DETAIL WORKSPACE */}
      {workspaceApp && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-950/80 backdrop-blur-sm animate-in fade-in">
          <div className="bg-slate-900 border border-slate-800 rounded-2xl max-w-4xl w-full p-6 shadow-2xl space-y-6 max-h-[90vh] overflow-y-auto">
            {/* Workspace Header */}
            <div className="flex flex-col sm:flex-row justify-between items-start sm:items-center gap-3 pb-4 border-b border-slate-800">
              <div>
                <div className="flex items-center space-x-2">
                  <span className="font-mono text-xs font-bold text-cyan-400">APP-{workspaceApp.id}</span>
                  <span className="text-slate-500">•</span>
                  <span className="text-xs font-bold text-slate-400">{workspaceApp.department || 'Engineering'}</span>
                </div>
                <h2 className="text-xl font-bold text-slate-100 mt-1">{workspaceApp.candidateName}</h2>
                <div className="text-xs text-slate-400 mt-0.5">
                  Applied for <strong className="text-slate-200">{workspaceApp.jobTitle}</strong>
                </div>
              </div>

              <div className="flex items-center space-x-2.5">
                <span className={`px-3 py-1 rounded-full text-xs font-bold uppercase border ${
                  workspaceApp.status === 'SELECTED' ? 'bg-emerald-950 text-emerald-400 border-emerald-800' :
                  workspaceApp.status === 'SHORTLISTED' ? 'bg-indigo-950 text-indigo-400 border-indigo-800' :
                  workspaceApp.status === 'INTERVIEW' ? 'bg-amber-950 text-amber-400 border-amber-800' :
                  workspaceApp.status === 'REJECTED' ? 'bg-rose-950 text-rose-400 border-rose-800' :
                  'bg-slate-950 text-slate-300 border-slate-700'
                }`}>
                  Current: {workspaceApp.status}
                </span>
                <button
                  onClick={() => setWorkspaceApp(null)}
                  className="text-slate-400 hover:text-slate-200 p-1.5 rounded-lg hover:bg-slate-800"
                >
                  <X className="w-5 h-5" />
                </button>
              </div>
            </div>

            {/* Stage Timeline Stepper */}
            <div className="p-4 bg-slate-950/80 rounded-xl border border-slate-800 space-y-2">
              <div className="text-[10px] font-bold text-slate-400 uppercase tracking-wider">
                Recruitment Orchestration Timeline
              </div>
              <div className="grid grid-cols-5 gap-2 text-center text-xs">
                {['APPLIED', 'SCREENING', 'SHORTLISTED', 'INTERVIEW', 'SELECTED'].map((stg) => {
                  const stagesOrder = ['APPLIED', 'SCREENING', 'SHORTLISTED', 'INTERVIEW', 'SELECTED'];
                  const appIdx = stagesOrder.indexOf(workspaceApp.status);
                  const thisIdx = stagesOrder.indexOf(stg);
                  const isDone = thisIdx <= appIdx && appIdx !== -1;

                  return (
                    <div key={stg} className="space-y-1">
                      <div className={`h-1.5 rounded-full ${
                        isDone ? 'bg-emerald-400' : 'bg-slate-800'
                      }`}></div>
                      <span className={`text-[10px] font-bold uppercase font-mono ${
                        isDone ? 'text-emerald-400' : 'text-slate-500'
                      }`}>
                        {stg}
                      </span>
                    </div>
                  );
                })}
              </div>
            </div>

            {/* Workspace Content: Candidate Info & Stage Controls */}
            <div className="grid grid-cols-1 md:grid-cols-3 gap-6">
              {/* Left 2 Cols: Profile & Cover Note */}
              <div className="md:col-span-2 space-y-4">
                <div className="p-4 bg-slate-950/60 rounded-xl border border-slate-800 space-y-3">
                  <h4 className="text-xs font-bold text-slate-200 uppercase tracking-wider flex items-center space-x-1.5">
                    <User className="w-3.5 h-3.5 text-cyan-400" />
                    <span>Candidate Credentials</span>
                  </h4>
                  <div className="grid grid-cols-2 gap-3 text-xs">
                    <div>
                      <span className="text-slate-500 text-[10px]">Email</span>
                      <div className="text-slate-200 font-mono truncate">{workspaceApp.candidateEmail}</div>
                    </div>
                    <div>
                      <span className="text-slate-500 text-[10px]">Experience</span>
                      <div className="text-slate-200">{workspaceCandidate?.experienceYears || 4} Years</div>
                    </div>
                    <div>
                      <span className="text-slate-500 text-[10px]">Location</span>
                      <div className="text-slate-200">{workspaceCandidate?.location || 'Remote / Hybrid'}</div>
                    </div>
                    <div>
                      <span className="text-slate-500 text-[10px]">Skills</span>
                      <div className="text-cyan-400 font-mono text-[11px] truncate">
                        {workspaceCandidate?.skills || 'Java, Spring Boot, React, SQL'}
                      </div>
                    </div>
                  </div>
                </div>

                <div className="p-4 bg-slate-950/60 rounded-xl border border-slate-800 space-y-2">
                  <h4 className="text-xs font-bold text-slate-200 uppercase tracking-wider flex items-center space-x-1.5">
                    <FileText className="w-3.5 h-3.5 text-blue-400" />
                    <span>Application Cover Note</span>
                  </h4>
                  <p className="text-xs text-slate-300 leading-relaxed bg-slate-900 p-3 rounded-lg border border-slate-800">
                    {workspaceApp.coverLetter || 'No cover letter provided.'}
                  </p>
                </div>

                {/* Interview Feedback Section */}
                <div className="p-4 bg-slate-950/60 rounded-xl border border-slate-800 space-y-2">
                  <h4 className="text-xs font-bold text-slate-200 uppercase tracking-wider flex items-center space-x-1.5">
                    <Star className="w-3.5 h-3.5 text-amber-400" />
                    <span>Recorded Technical Evaluations</span>
                  </h4>
                  {workspaceInterviews.length === 0 ? (
                    <div className="text-xs text-slate-500 py-3 text-center">No interview evaluations conducted yet.</div>
                  ) : (
                    workspaceInterviews.map((iv) => (
                      <div key={iv.id} className="p-2.5 bg-slate-900 rounded-lg border border-slate-800 text-xs space-y-1">
                        <div className="flex justify-between items-center">
                          <span className="font-bold text-slate-200">{iv.interviewerName} ({iv.interviewType || 'Tech'})</span>
                          <div className="flex items-center space-x-2">
                            {iv.rating && (
                              <span className="text-[10px] font-bold px-2 py-0.5 rounded bg-emerald-500/10 text-emerald-300 border border-emerald-500/30 font-mono">
                                Rating: {iv.rating}/5
                              </span>
                            )}
                            <span className="text-[10px] font-bold px-2 py-0.5 rounded bg-amber-500/10 text-amber-400 border border-amber-500/20 uppercase font-mono">
                              {iv.status}
                            </span>
                          </div>
                        </div>
                        <div className="text-[10px] text-slate-400 font-mono">
                          {iv.scheduledTime ? new Date(iv.scheduledTime).toLocaleString() : 'TBD'} • {iv.durationMinutes || 45} mins
                        </div>
                        {iv.feedback && (
                          <div className="text-[11px] text-emerald-300 bg-emerald-950/30 p-2 rounded border border-emerald-900/50 mt-1">
                            {iv.feedback}
                          </div>
                        )}
                      </div>
                    ))
                  )}
                </div>
              </div>

              {/* Right Col: Role-based Stage Actions */}
              <div className="space-y-4">
                <div className="p-4 bg-slate-950/80 rounded-xl border border-slate-800 space-y-3">
                  <h4 className="text-xs font-bold text-slate-200 uppercase tracking-wider flex items-center space-x-1.5">
                    <GitMerge className="w-3.5 h-3.5 text-cyan-400" />
                    <span>Pipeline Stage Controls</span>
                  </h4>

                  {recruiters.length > 0 && (
                    <div>
                      <label className="block text-[10px] font-bold text-slate-400 uppercase mb-1">
                        Assigned Recruiter
                      </label>
                      <select
                        value={workspaceApp.recruiterId || ''}
                        onChange={(e) => handleAssignRecruiter(workspaceApp, e.target.value)}
                        className="w-full bg-slate-900 border border-slate-800 rounded-lg px-2.5 py-1.5 text-xs text-slate-200 focus:outline-none focus:border-cyan-500"
                      >
                        <option value="" disabled>Select Recruiter...</option>
                        {recruiters.map(r => (
                          <option key={r.id} value={r.id}>{r.name}</option>
                        ))}
                      </select>
                    </div>
                  )}

                  {workspaceApp.rejectionReason && (
                    <div className="p-2.5 bg-rose-950/30 border border-rose-800/60 rounded-lg text-[11px] text-rose-300">
                      <strong>Rejection Reason:</strong> {workspaceApp.rejectionReason}
                    </div>
                  )}

                  <div className="space-y-2">
                    <button
                      onClick={() => handleStageChange(workspaceApp, 'SCREENING')}
                      className="w-full py-2 px-3 bg-slate-900 hover:bg-slate-800 text-slate-200 font-semibold rounded-lg text-xs border border-slate-800 text-left transition-colors flex items-center justify-between"
                    >
                      <span>Move to Screening</span>
                      <ArrowRight className="w-3.5 h-3.5 text-slate-400" />
                    </button>

                    <button
                      onClick={() => handleStageChange(workspaceApp, 'SHORTLISTED')}
                      className="w-full py-2 px-3 bg-indigo-950/40 hover:bg-indigo-900/40 text-indigo-300 font-semibold rounded-lg text-xs border border-indigo-800/60 text-left transition-colors flex items-center justify-between"
                    >
                      <span>Shortlist for Interview</span>
                      <ArrowRight className="w-3.5 h-3.5 text-indigo-400" />
                    </button>

                    <button
                      onClick={() => handleStageChange(workspaceApp, 'INTERVIEW')}
                      className="w-full py-2 px-3 bg-amber-950/40 hover:bg-amber-900/40 text-amber-300 font-semibold rounded-lg text-xs border border-amber-800/60 text-left transition-colors flex items-center justify-between"
                    >
                      <span>Advance to Interview</span>
                      <ArrowRight className="w-3.5 h-3.5 text-amber-400" />
                    </button>

                    <button
                      onClick={() => handleStageChange(workspaceApp, 'ON_HOLD')}
                      className="w-full py-2 px-3 bg-slate-900 hover:bg-slate-800 text-slate-300 font-semibold rounded-lg text-xs border border-slate-800 text-left transition-colors flex items-center justify-between"
                    >
                      <span>Put on Hold</span>
                      <Clock className="w-3.5 h-3.5 text-slate-400" />
                    </button>

                    {/* HR Final Offer / Selection Decision */}
                    {isHrOrAdmin && (
                      <>
                        <button
                          onClick={() => handleStageChange(workspaceApp, 'SELECTED')}
                          className="w-full py-2 px-3 bg-emerald-950/60 hover:bg-emerald-900/60 text-emerald-300 font-bold rounded-lg text-xs border border-emerald-800 text-left transition-colors flex items-center justify-between"
                        >
                          <span>Select Candidate</span>
                          <CheckCircle2 className="w-3.5 h-3.5 text-emerald-400" />
                        </button>
                        <button
                          onClick={() => handleStageChange(workspaceApp, 'OFFER')}
                          className="w-full py-2 px-3 bg-cyan-950/60 hover:bg-cyan-900/60 text-cyan-300 font-bold rounded-lg text-xs border border-cyan-800 text-left transition-colors flex items-center justify-between"
                        >
                          <span>Approve Offer (HR)</span>
                          <CheckCircle2 className="w-3.5 h-3.5 text-cyan-400" />
                        </button>
                        <button
                          onClick={() => handleStageChange(workspaceApp, 'HIRED')}
                          className="w-full py-2 px-3 bg-emerald-600/20 hover:bg-emerald-600/30 text-emerald-200 font-bold rounded-lg text-xs border border-emerald-600/50 text-left transition-colors flex items-center justify-between"
                        >
                          <span>Mark Hired (HR Final)</span>
                          <CheckCircle2 className="w-3.5 h-3.5 text-emerald-300" />
                        </button>
                      </>
                    )}

                    {!showRejectPrompt ? (
                      <button
                        onClick={() => setShowRejectPrompt(true)}
                        className="w-full py-2 px-3 bg-rose-950/40 hover:bg-rose-900/40 text-rose-300 font-semibold rounded-lg text-xs border border-rose-800/60 text-left transition-colors flex items-center justify-between"
                      >
                        <span>Reject Application</span>
                        <XCircle className="w-3.5 h-3.5 text-rose-400" />
                      </button>
                    ) : (
                      <div className="p-2.5 bg-rose-950/30 border border-rose-800/60 rounded-lg space-y-2">
                        <textarea
                          rows="2"
                          value={rejectReasonInput}
                          onChange={(e) => setRejectReasonInput(e.target.value)}
                          placeholder="Reason for rejection (sent in status feedback)..."
                          className="w-full bg-slate-900 border border-rose-800/50 rounded-lg p-2 text-xs text-slate-100 focus:outline-none"
                        />
                        <div className="flex justify-end space-x-2">
                          <button
                            type="button"
                            onClick={() => { setShowRejectPrompt(false); setRejectReasonInput(''); }}
                            className="px-2.5 py-1 bg-slate-800 text-slate-300 rounded text-[11px]"
                          >
                            Cancel
                          </button>
                          <button
                            type="button"
                            onClick={() => handleStageChange(workspaceApp, 'REJECTED', rejectReasonInput || 'Not selected for this role')}
                            className="px-2.5 py-1 bg-rose-600 hover:bg-rose-500 text-white font-bold rounded text-[11px]"
                          >
                            Confirm Reject
                          </button>
                        </div>
                      </div>
                    )}
                  </div>
                </div>

                <div className="p-3.5 bg-slate-950 rounded-xl border border-slate-800 text-[11px] text-slate-400 space-y-1">
                  <div><strong>State Synchronization:</strong></div>
                  <div>Changing stage updates both Application and Pipeline microservice entities with backend audit logs.</div>
                </div>
              </div>
            </div>
          </div>
        </div>
      )}

      {/* MODAL: SCHEDULE INTERVIEW (PREFILLED CANDIDATE & JOB) */}
      {scheduleTargetApp && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-950/80 backdrop-blur-sm">
          <div className="bg-slate-900 border border-slate-800 rounded-2xl max-w-lg w-full p-6 shadow-2xl space-y-4">
            <div className="flex justify-between items-start pb-3 border-b border-slate-800">
              <div>
                <h3 className="text-base font-bold text-slate-100 flex items-center space-x-2">
                  <Calendar className="w-4 h-4 text-amber-400" />
                  <span>Schedule Candidate Interview</span>
                </h3>
                <p className="text-[11px] text-slate-400 mt-0.5">
                  Application <span className="font-mono text-cyan-400">APP-{scheduleTargetApp.id}</span>
                </p>
              </div>
              <button
                onClick={() => setScheduleTargetApp(null)}
                className="text-slate-400 hover:text-slate-200 p-1 rounded-lg hover:bg-slate-800"
              >
                ✕
              </button>
            </div>

            <form onSubmit={handleScheduleInterviewSubmit} className="space-y-3.5 text-xs">
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 p-3 bg-slate-950 rounded-xl border border-slate-800">
                <div>
                  <span className="text-[10px] uppercase text-slate-500 font-bold">Candidate</span>
                  <div className="text-slate-100 font-bold mt-0.5">{scheduleTargetApp.candidateName}</div>
                  <div className="text-[10px] text-slate-400 truncate">{scheduleTargetApp.candidateEmail}</div>
                </div>
                <div>
                  <span className="text-[10px] uppercase text-slate-500 font-bold">Job Requisition</span>
                  <div className="text-cyan-400 font-bold mt-0.5">{scheduleTargetApp.jobTitle}</div>
                  <div className="text-[10px] text-slate-400">{scheduleTargetApp.department || 'Engineering'}</div>
                </div>
              </div>

              <div>
                <label className="block font-semibold text-slate-300 mb-1">Active Interviewer *</label>
                <select
                  required
                  value={scheduleForm.interviewerId}
                  onChange={(e) => setScheduleForm({ ...scheduleForm, interviewerId: e.target.value })}
                  className="w-full bg-slate-800 border border-slate-700 rounded-xl p-2.5 text-slate-100 focus:border-amber-500"
                >
                  <option value="">-- Choose Active Interviewer --</option>
                  {interviewers.map(u => (
                    <option key={u.id} value={u.id}>{u.name} ({u.email})</option>
                  ))}
                </select>
              </div>

              <div className="grid grid-cols-3 gap-3">
                <div>
                  <label className="block font-semibold text-slate-300 mb-1">Date *</label>
                  <input
                    type="date"
                    required
                    value={scheduleForm.date}
                    onChange={(e) => setScheduleForm({ ...scheduleForm, date: e.target.value })}
                    className="w-full bg-slate-800 border border-slate-700 rounded-xl p-2 text-slate-100"
                  />
                </div>
                <div>
                  <label className="block font-semibold text-slate-300 mb-1">Time *</label>
                  <input
                    type="time"
                    required
                    value={scheduleForm.time}
                    onChange={(e) => setScheduleForm({ ...scheduleForm, time: e.target.value })}
                    className="w-full bg-slate-800 border border-slate-700 rounded-xl p-2 text-slate-100"
                  />
                </div>
                <div>
                  <label className="block font-semibold text-slate-300 mb-1">Duration *</label>
                  <select
                    value={scheduleForm.durationMinutes}
                    onChange={(e) => setScheduleForm({ ...scheduleForm, durationMinutes: Number(e.target.value) })}
                    className="w-full bg-slate-800 border border-slate-700 rounded-xl p-2 text-slate-100"
                  >
                    <option value={30}>30 mins</option>
                    <option value={45}>45 mins</option>
                    <option value={60}>60 mins</option>
                    <option value={90}>90 mins</option>
                  </select>
                </div>
              </div>

              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="block font-semibold text-slate-300 mb-1">Interview Round</label>
                  <select
                    value={scheduleForm.round}
                    onChange={(e) => setScheduleForm({ ...scheduleForm, round: e.target.value })}
                    className="w-full bg-slate-800 border border-slate-700 rounded-xl p-2 text-slate-100"
                  >
                    <option value="Technical Round">Technical Round</option>
                    <option value="System Architecture">System Architecture</option>
                    <option value="HR Screening">HR Screening</option>
                    <option value="Managerial Round">Managerial Round</option>
                  </select>
                </div>
                <div>
                  <label className="block font-semibold text-slate-300 mb-1">Interview Mode</label>
                  <select
                    value={scheduleForm.mode}
                    onChange={(e) => setScheduleForm({ ...scheduleForm, mode: e.target.value })}
                    className="w-full bg-slate-800 border border-slate-700 rounded-xl p-2 text-slate-100"
                  >
                    <option value="Online">Online (Video Call)</option>
                    <option value="In-Office">In-Office</option>
                  </select>
                </div>
              </div>

              <div>
                <label className="block font-semibold text-slate-300 mb-1">Meeting Link / Location</label>
                <input
                  type="text"
                  required={scheduleForm.mode === 'Online'}
                  value={scheduleForm.meetingLink}
                  onChange={(e) => setScheduleForm({ ...scheduleForm, meetingLink: e.target.value })}
                  placeholder="https://meet.company.com/room-id"
                  className="w-full bg-slate-800 border border-slate-700 rounded-xl p-2.5 text-slate-100"
                />
              </div>

              <div className="pt-3 border-t border-slate-800 flex justify-end space-x-2.5">
                <button
                  type="button"
                  onClick={() => setScheduleTargetApp(null)}
                  className="px-4 py-2 bg-slate-800 hover:bg-slate-700 text-slate-300 font-semibold rounded-xl text-xs"
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  disabled={scheduling}
                  className="px-5 py-2 bg-gradient-to-r from-amber-500 to-amber-600 hover:from-amber-400 hover:to-amber-500 text-slate-950 font-bold rounded-xl text-xs shadow-md"
                >
                  {scheduling ? 'Scheduling...' : 'Confirm & Schedule Interview'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* MODAL: CREATE APPLICATION */}
      {showApplyModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-950/80 backdrop-blur-sm animate-in fade-in">
          <div className="bg-slate-900 border border-slate-800 rounded-2xl max-w-lg w-full p-6 shadow-2xl space-y-4">
            <div className="flex justify-between items-start pb-3 border-b border-slate-800">
              <h3 className="text-base font-bold text-slate-100">Create Candidate Application</h3>
              <button
                onClick={() => setShowApplyModal(false)}
                className="text-slate-400 hover:text-slate-200 p-1 rounded-lg hover:bg-slate-800"
              >
                ✕
              </button>
            </div>

            <form onSubmit={handleCreateApplication} className="space-y-4 text-xs">
              <div>
                <label className="block text-[11px] font-semibold text-slate-300 mb-1">Select Candidate</label>
                <select
                  required
                  value={selectedCandidateId}
                  onChange={(e) => setSelectedCandidateId(e.target.value)}
                  className="w-full bg-slate-950 border border-slate-800 rounded-xl px-3 py-2 text-xs text-slate-100 focus:outline-none focus:border-cyan-500"
                >
                  <option value="">Choose candidate...</option>
                  {candidates.map(c => (
                    <option key={c.id} value={c.id}>{c.fullName || c.name} ({c.email})</option>
                  ))}
                </select>
              </div>

              <div>
                <label className="block text-[11px] font-semibold text-slate-300 mb-1">Select Job Requisition</label>
                <select
                  required
                  value={selectedJobId}
                  onChange={(e) => setSelectedJobId(e.target.value)}
                  className="w-full bg-slate-950 border border-slate-800 rounded-xl px-3 py-2 text-xs text-slate-100 focus:outline-none focus:border-cyan-500"
                >
                  <option value="">Choose requisition...</option>
                  {jobs.map(j => (
                    <option key={j.id} value={j.id}>{j.title} ({j.department})</option>
                  ))}
                </select>
              </div>

              <div>
                <label className="block text-[11px] font-semibold text-slate-300 mb-1">Application Notes / Pitch</label>
                <textarea
                  rows="3"
                  value={coverLetter}
                  onChange={(e) => setCoverLetter(e.target.value)}
                  placeholder="Candidate profile screening notes..."
                  className="w-full bg-slate-950 border border-slate-800 rounded-xl p-3 text-xs text-slate-100 focus:outline-none focus:border-cyan-500"
                ></textarea>
              </div>

              <div className="pt-3 border-t border-slate-800 flex justify-end space-x-2.5">
                <button
                  type="button"
                  onClick={() => setShowApplyModal(false)}
                  className="px-4 py-2 bg-slate-800 hover:bg-slate-700 text-slate-300 font-semibold rounded-xl text-xs transition-colors"
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  disabled={submitting}
                  className="px-5 py-2 bg-gradient-to-r from-cyan-600 via-blue-600 to-indigo-600 hover:from-cyan-500 hover:to-indigo-500 text-white font-bold rounded-xl text-xs transition-all shadow-lg shadow-cyan-600/20 flex items-center space-x-1.5"
                >
                  <span>{submitting ? 'Creating...' : 'Submit Application'}</span>
                  <CheckCircle2 className="w-4 h-4" />
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
};

export default Applications;
